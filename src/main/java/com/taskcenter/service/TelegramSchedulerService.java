package com.taskcenter.service;

import com.taskcenter.dto.TelegramReminderTaskDto;
import com.taskcenter.model.TelegramReminderLog;
import com.taskcenter.model.User;
import com.taskcenter.model.Workspace;
import com.taskcenter.repository.TaskRepository;
import com.taskcenter.repository.TelegramReminderLogRepository;
import com.taskcenter.repository.UserRepository;
import com.taskcenter.repository.WorkspaceRepository;
import com.taskcenter.util.TelegramUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Telegram eslatma (DUE_TOMORROW) va kunlik digest (DAILY_DIGEST) scheduler.
 * <p>
 * Spring Boot default TaskScheduler single-threaded, shuning uchun bitta JVM da
 * bir vaqtda ikki nusxa ishlamaydi. Ko'p instansiyali deploymentda ShedLock
 * yoki DB-level lock kerak.
 */
@Slf4j
@Service
@ConditionalOnProperty(name = "telegram.bot.token")
public class TelegramSchedulerService {

    private static final int TELEGRAM_MAX_TEXT_LENGTH = 4096;
    private static final int MAX_INLINE_BUTTONS = 10;
    private static final int BUTTON_TITLE_MAX_LENGTH = 30;

    private final TaskRepository taskRepository;
    private final TelegramReminderLogRepository reminderLogRepository;
    private final UserRepository userRepository;
    private final WorkspaceRepository workspaceRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;
    private final String miniappBaseUrl;
    private final boolean deadlineEnabled;

    public TelegramSchedulerService(
            TaskRepository taskRepository,
            TelegramReminderLogRepository reminderLogRepository,
            UserRepository userRepository,
            WorkspaceRepository workspaceRepository,
            ApplicationEventPublisher eventPublisher,
            Clock clock,
            @org.springframework.beans.factory.annotation.Value("${telegram.miniapp.base-url:https://task-centr-backend.onrender.com}") String miniappBaseUrl,
            @org.springframework.beans.factory.annotation.Value("${telegram.reminders.deadline-enabled:false}") boolean deadlineEnabled) {
        this.taskRepository = taskRepository;
        this.reminderLogRepository = reminderLogRepository;
        this.userRepository = userRepository;
        this.workspaceRepository = workspaceRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
        this.miniappBaseUrl = miniappBaseUrl;
        this.deadlineEnabled = deadlineEnabled;
    }

    public static final ZoneId ASIA_TASHKENT = TelegramUtil.TASHKENT_ZONE;

    private LocalDate getTashkentDate() {
        return LocalDate.now(clock.withZone(ASIA_TASHKENT));
    }

    private LocalTime getTashkentTime() {
        return LocalTime.now(clock.withZone(ASIA_TASHKENT));
    }

    private LocalDateTime getTashkentDateTime() {
        return LocalDateTime.now(clock.withZone(ASIA_TASHKENT));
    }

    // ────────────────── Scheduled entry points ──────────────────

    /**
     * Har kuni 18:00 (Asia/Tashkent) da ertangi muddatli vazifalar uchun eslatma.
     */
    @Scheduled(cron = "${telegram.scheduler.reminder-cron:0 0 18 * * *}", zone = "Asia/Tashkent")
    @SchedulerLock(name = "scheduleDueTomorrowReminders", lockAtMostFor = "15m", lockAtLeastFor = "5m")
    public void scheduleDueTomorrowReminders() {
        LocalDate tashkentDate = getTashkentDate();
        tryRunGlobalJob("REMINDER_" + tashkentDate, () -> sendDueTomorrowReminders(getTashkentDateTime()));
    }

    /**
     * Har kuni 08:00 (Asia/Tashkent) da kunlik digest.
     */
    @Scheduled(cron = "${telegram.scheduler.digest-cron:0 0 8 * * *}", zone = "Asia/Tashkent")
    @SchedulerLock(name = "scheduleDailyDigest", lockAtMostFor = "15m", lockAtLeastFor = "5m")
    public void scheduleDailyDigest() {
        LocalDate tashkentDate = getTashkentDate();
        tryRunGlobalJob("DIGEST_" + tashkentDate, () -> sendDailyDigest(getTashkentDateTime()));
    }

    @org.springframework.scheduling.annotation.Async
    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        catchUpMissedSchedules();
    }

    @Scheduled(fixedRate = 1800000, initialDelay = 60000)
    @SchedulerLock(name = "catchUpSchedules", lockAtMostFor = "10m", lockAtLeastFor = "1m")
    public void catchUpSchedules() {
        catchUpMissedSchedules();
    }

    private void catchUpMissedSchedules() {
        LocalDate tashkentDate = getTashkentDate();
        LocalTime tashkentTime = getTashkentTime();
        LocalDateTime tashkentNow = getTashkentDateTime();

        if (tashkentTime.isAfter(LocalTime.of(8, 0))) {
            tryRunGlobalJob("DIGEST_" + tashkentDate, () -> sendDailyDigest(tashkentNow));
        }
        if (tashkentTime.isAfter(LocalTime.of(18, 0))) {
            tryRunGlobalJob("REMINDER_" + tashkentDate, () -> sendDueTomorrowReminders(tashkentNow));
        }
    }

    void tryRunGlobalJob(String jobKey, Runnable job) {
        int claimed;
        try {
            claimed = reminderLogRepository.claimLogKey(jobKey, TelegramReminderLog.ReminderType.GLOBAL_JOB_LOCK.name());
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            log.info("Global job [{}] already sent/claimed (unique violation), skipping", jobKey);
            return;
        } catch (Exception e) {
            log.error("Error claiming global job [{}], log_key=[{}]: {}", jobKey, jobKey, e.getMessage(), e);
            return;
        }

        if (claimed == 0) {
            log.info("Global job [{}] already claimed/sent, skipping", jobKey);
            return;
        }

        try {
            job.run();
        } catch (Exception e) {
            log.error("Error running global job [{}], log_key=[{}]: {}", jobKey, jobKey, e.getMessage(), e);
            // At-least-once semantics: Agar xatolik yuz bersa, qayta urinish (retry) imkoni bo'lishi uchun claim o'chiriladi.
            try {
                reminderLogRepository.deleteByLogKey(jobKey);
            } catch (Exception ex) {
                log.error("Failed to release claim for global job [{}], log_key=[{}]: {}", jobKey, jobKey, ex.getMessage(), ex);
            }
        }
    }

    // ────────────────── Inner logic (test uchun) ──────────────────

    /**
     * Ertaga muddati keladigan, bajarilmagan tasklarni assignee'larga eslatadi.
     * <p>
     * Har task uchun telegram_reminder_log ga yozib qo'yadi (unique buzilsa yubormas).
     *
     * @param now joriy vaqt (test uchun parametr)
     */
    void sendDueTomorrowReminders(LocalDateTime now) {
        if (!deadlineEnabled) {
            log.debug("Telegram deadline eslatmalari o'chirilgan (telegram.reminders.deadline-enabled=false)");
            return;
        }
        LocalDate tomorrow = now.toLocalDate().plusDays(1);

        List<TelegramReminderTaskDto> tasks = taskRepository
                .findTasksWithAssigneesForTelegramReminder(tomorrow, tomorrow);

        if (tasks.isEmpty()) {
            log.debug("Ertangi muddatli vazifalar topilmadi: {}", tomorrow);
            return;
        }

        // Userlarni batch yuklash (quiet hours uchun)
        Set<String> userIds = tasks.stream()
                .map(TelegramReminderTaskDto::getUserId)
                .collect(Collectors.toSet());
        Map<String, User> userMap = userRepository.findByIdIn(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        // Userlar bo'yicha guruhlash
        Map<String, List<TelegramReminderTaskDto>> byUser = tasks.stream()
                .collect(Collectors.groupingBy(TelegramReminderTaskDto::getUserId));

        // Read reminder claims for all relevant task IDs in bounded batches,
        // keyed by the exact (userId, taskId) pair. A failed read stops this job
        // before publishing, allowing the global claim retry path to recover.
        List<String> taskIds = tasks.stream().map(TelegramReminderTaskDto::getTaskId).distinct().toList();
        Map<String, Set<String>> sentByUser = new HashMap<>();
        for (int offset = 0; offset < taskIds.size(); offset += 500) {
            List<String> batch = taskIds.subList(offset, Math.min(offset + 500, taskIds.size()));
            for (TelegramReminderLog log : reminderLogRepository.findByTypeAndTaskIdIn(
                    TelegramReminderLog.ReminderType.DUE_TOMORROW, batch)) {
                if (byUser.containsKey(log.getUserId())) {
                    sentByUser.computeIfAbsent(log.getUserId(), ignored -> new HashSet<>()).add(log.getTaskId());
                }
            }
        }

        for (Map.Entry<String, List<TelegramReminderTaskDto>> entry : byUser.entrySet()) {
            String userId = entry.getKey();
            Long chatId = entry.getValue().isEmpty() ? null : entry.getValue().get(0).getTelegramChatId();
            try {
                processReminderForUser(userId, entry.getValue(), userMap, now, tomorrow,
                        sentByUser.getOrDefault(userId, Set.of()));
            } catch (Exception e) {
                log.error("Eslatma yuborishda xato: job=DUE_TOMORROW, userId={}, chatId={}: {}", userId, chatId, e.getMessage(), e);
            }
        }
    }

    /**
     * Kunlik digest: bugun muddati va muddati o'tgan bajarilmagan tasklar.
     *
     * @param now joriy vaqt (test uchun parametr)
     */
    void sendDailyDigest(LocalDateTime now) {
        if (!deadlineEnabled) {
            log.debug("Telegram deadline eslatmalari o'chirilgan (telegram.reminders.deadline-enabled=false)");
            return;
        }
        LocalDate today = now.toLocalDate();

        List<TelegramReminderTaskDto> tasks = taskRepository.findTasksForTelegramDigest(today);

        if (tasks.isEmpty()) {
            log.debug("Digest uchun vazifalar topilmadi");
            return;
        }

        // Userlarni batch yuklash (quiet hours uchun)
        Set<String> userIds = tasks.stream()
                .map(TelegramReminderTaskDto::getUserId)
                .collect(Collectors.toSet());
        Map<String, User> userMap = userRepository.findByIdIn(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        // Workspace nomlarini batch yuklash
        Set<String> wsIds = tasks.stream()
                .map(TelegramReminderTaskDto::getWorkspaceId)
                .collect(Collectors.toSet());
        Map<String, String> wsNameMap = workspaceRepository.findAllById(wsIds).stream()
                .collect(Collectors.toMap(Workspace::getId, Workspace::getTitle));

        // Userlar bo'yicha guruhlash
        Map<String, List<TelegramReminderTaskDto>> byUser = tasks.stream()
                .collect(Collectors.groupingBy(TelegramReminderTaskDto::getUserId));

        for (Map.Entry<String, List<TelegramReminderTaskDto>> entry : byUser.entrySet()) {
            String userId = entry.getKey();
            Long chatId = entry.getValue().isEmpty() ? null : entry.getValue().get(0).getTelegramChatId();
            try {
                processDigestForUser(userId, entry.getValue(), userMap, wsNameMap, now, today);
            } catch (Exception e) {
                log.error("Digest yuborishda xato: job=DAILY_DIGEST, userId={}, chatId={}: {}", userId, chatId, e.getMessage(), e);
            }
        }
    }

    // ────────────────── Per-user processing ──────────────────

    private void processReminderForUser(String userId,
                                        List<TelegramReminderTaskDto> userTasks,
                                        Map<String, User> userMap,
                                        LocalDateTime now,
                                        LocalDate tomorrow,
                                        Set<String> sentTaskIds) {
        Long chatId = userTasks.get(0).getTelegramChatId();
        if (chatId == null) return;

        // Sokin soatlar tekshiruvi
        User user = userMap.get(userId);
        LocalTime userLocalTime = now != null ? now.toLocalTime() : getTashkentTime();
        if (user != null && isInQuietHours(userLocalTime,
                user.getTelegramQuietStart(), user.getTelegramQuietEnd())) {
            log.debug("Sokin soat, eslatma yuborilmaydi: userId={}", userId);
            return;
        }

        Set<String> alreadySentTaskIds = new HashSet<>(sentTaskIds);
        List<TelegramReminderTaskDto> newTasks = new ArrayList<>();
        List<TelegramReminderLog> logsToSave = new ArrayList<>();
        for (TelegramReminderTaskDto task : userTasks) {
            if (!alreadySentTaskIds.add(task.getTaskId())) {
                continue;
            }
            logsToSave.add(TelegramReminderLog.builder()
                    .taskId(task.getTaskId())
                    .userId(userId)
                    .type(TelegramReminderLog.ReminderType.DUE_TOMORROW)
                    .build());
            newTasks.add(task);
        }
        
        if (!logsToSave.isEmpty()) {
            try {
                reminderLogRepository.saveAll(logsToSave);
            } catch (org.springframework.dao.DataIntegrityViolationException e) {
                log.info("Eslatma logi allaqachon mavjud (unique violation): userId={}", userId);
                return; // Another claim won; do not send a duplicate.
            } catch (Exception e) {
                log.error("Eslatma logi saqlashda xato: job=DUE_TOMORROW, userId={}, chatId={}: {}", userId, chatId, e.getMessage(), e);
                return; // Do not publish without persisted deduplication state.
            }
        }

        if (newTasks.isEmpty()) return;

        // Xabar tuzish
        StringBuilder sb = new StringBuilder();
        sb.append("⏰ <b>Ertaga muddati tugaydigan vazifalar</b>\n");
        sb.append("📅 ").append(tomorrow).append("\n\n");
        
        int shown = 0;
        int totalTasks = newTasks.size();
        for (TelegramReminderTaskDto t : newTasks) {
            String line = "📋 " + TelegramUtil.escapeHtml(t.getTitle()) + "\n";
            int remaining = totalTasks - shown;
            String suffix = "... va yana " + remaining + " ta";
            if (sb.length() + line.length() > TELEGRAM_MAX_TEXT_LENGTH - suffix.length() - 1) {
                sb.append(suffix);
                break;
            }
            sb.append(line);
            shown++;
        }

        // TASK_VIEW va WebApp inline tugmalar (max 10)
        int maxButtons = Math.min(newTasks.size(), MAX_INLINE_BUTTONS);
        InlineKeyboardMarkup keyboard = new InlineKeyboardMarkup();
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        for (int i = 0; i < maxButtons; i++) {
            TelegramReminderTaskDto t = newTasks.get(i);
            InlineKeyboardButton btn = new InlineKeyboardButton();
            String btnTitle = t.getTitle();
            if (btnTitle.length() > BUTTON_TITLE_MAX_LENGTH) {
                btnTitle = btnTitle.substring(0, BUTTON_TITLE_MAX_LENGTH - 3) + "...";
            }
            btn.setText("📋 " + btnTitle);
            btn.setCallbackData("TASK_VIEW_" + t.getTaskId());
            rows.add(List.of(btn));

            InlineKeyboardButton webAppBtn = new InlineKeyboardButton();
            webAppBtn.setText("📱 Ochish");
            webAppBtn.setWebApp(new org.telegram.telegrambots.meta.api.objects.webapp.WebAppInfo(miniappBaseUrl + "/app/?task=" + t.getTaskId()));
            rows.add(List.of(webAppBtn));
        }
        keyboard.setKeyboard(rows);

        eventPublisher.publishEvent(new TelegramMessageEvent(chatId, sb.toString(), keyboard));
    }

    private void processDigestForUser(String userId,
                                      List<TelegramReminderTaskDto> userTasks,
                                      Map<String, User> userMap,
                                      Map<String, String> wsNameMap,
                                      LocalDateTime now,
                                      LocalDate today) {
        Long chatId = userTasks.get(0).getTelegramChatId();
        if (chatId == null) return;

        // Sokin soatlar tekshiruvi
        User user = userMap.get(userId);
        LocalTime userLocalTime = now != null ? now.toLocalTime() : getTashkentTime();
        if (user != null && isInQuietHours(userLocalTime,
                user.getTelegramQuietStart(), user.getTelegramQuietEnd())) {
            log.debug("Sokin soat, digest yuborilmaydi: userId={}", userId);
            return;
        }

        // Statistika
        long todayCount = userTasks.stream()
                .filter(t -> t.getDueDate().isEqual(today)).count();
        long overdueCount = userTasks.stream()
                .filter(t -> t.getDueDate().isBefore(today)).count();

        // Xabar tuzish
        StringBuilder sb = new StringBuilder();
        sb.append("📊 <b>Kunlik hisobot</b>\n\n");
        if (todayCount > 0) {
            sb.append("📅 Bugun muddati: ").append(todayCount).append(" ta\n");
        }
        if (overdueCount > 0) {
            sb.append("🔴 Muddati o'tgan: ").append(overdueCount).append(" ta\n");
        }
        sb.append("\n");

        int shown = 0;
        int totalTasks = userTasks.size();
        for (TelegramReminderTaskDto t : userTasks) {
            String wsName = wsNameMap.getOrDefault(t.getWorkspaceId(), "—");
            String emoji = t.getDueDate().isBefore(today) ? "🔴" : "📅";
            String line = emoji + " " + TelegramUtil.escapeHtml(t.getTitle())
                    + " | " + TelegramUtil.escapeHtml(wsName)
                    + " | " + t.getDueDate() + "\n";

            int remaining = totalTasks - shown;
            String suffix = "... va yana " + remaining + " ta";
            if (sb.length() + line.length() > TELEGRAM_MAX_TEXT_LENGTH - suffix.length() - 1) {
                sb.append(suffix);
                break;
            }
            sb.append(line);
            shown++;
        }

        // TASK_VIEW inline tugmalar (max 10)
        int maxButtons = Math.min(userTasks.size(), MAX_INLINE_BUTTONS);
        InlineKeyboardMarkup keyboard = new InlineKeyboardMarkup();
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        for (int i = 0; i < maxButtons; i++) {
            TelegramReminderTaskDto t = userTasks.get(i);
            InlineKeyboardButton btn = new InlineKeyboardButton();
            String btnTitle = t.getTitle();
            if (btnTitle.length() > BUTTON_TITLE_MAX_LENGTH) {
                btnTitle = btnTitle.substring(0, BUTTON_TITLE_MAX_LENGTH - 3) + "...";
            }
            btn.setText("📋 " + btnTitle);
            btn.setCallbackData("TASK_VIEW_" + t.getTaskId());
            rows.add(List.of(btn));

            InlineKeyboardButton webAppBtn = new InlineKeyboardButton();
            webAppBtn.setText("📱 Ochish");
            webAppBtn.setWebApp(new org.telegram.telegrambots.meta.api.objects.webapp.WebAppInfo(miniappBaseUrl + "/app/?task=" + t.getTaskId()));
            rows.add(List.of(webAppBtn));
        }
        keyboard.setKeyboard(rows);

        eventPublisher.publishEvent(new TelegramMessageEvent(chatId, sb.toString(), keyboard));
    }

    // ────────────────── Quiet hours ──────────────────

    /**
     * Berilgan vaqt sokin soatlar orasida ekanligini tekshiradi.
     * Tun bo'ylab o'tadigan oraliqlar ham qo'llab-quvvatlanadi (masalan, 22:00–08:00).
     *
     * @param now   tekshiriladigan vaqt
     * @param start sokin soat boshlanishi (null bo'lsa cheklov yo'q)
     * @param end   sokin soat tugashi (null bo'lsa cheklov yo'q)
     * @return true — sokin soatda, yubormaslik kerak
     */
    static boolean isInQuietHours(LocalTime now, LocalTime start, LocalTime end) {
        return TelegramUtil.isInQuietHours(now, start, end);
    }
}
