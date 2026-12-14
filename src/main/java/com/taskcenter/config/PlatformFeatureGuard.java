package com.taskcenter.config;

import com.taskcenter.dto.TestEmailResponse;
import com.taskcenter.model.EmailDeliveryStatus;
import com.taskcenter.model.PlatformSetting.Key;
import com.taskcenter.service.EmailService.EmailDeliveryResult;
import com.taskcenter.service.PlatformControlService;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Aspect
@Component
@RequiredArgsConstructor
public class PlatformFeatureGuard {
    private final PlatformControlService controls;

    @Before("execution(* com.taskcenter.service.AuthService.register(..))")
    public void registration() {
        require(Key.REGISTRATION);
    }

    @Before("execution(* com.taskcenter.service.WorkspaceService.createWorkspace(..))")
    public void workspaceCreation() {
        require(Key.WORKSPACE_CREATION);
    }

    @Before("execution(* com.taskcenter.controller.TelegramAuthController.*(..)) || "
            + "execution(* com.taskcenter.controller.TelegramLoginController.*(..)) || "
            + "execution(* com.taskcenter.controller.RegistrationVerificationController.startTelegramBotLink(..)) || "
            + "execution(* com.taskcenter.controller.RegistrationVerificationController.linkTelegramMiniApp(..))")
    public void telegramLogin() {
        require(Key.TELEGRAM);
    }

    @Around("execution(void com.taskcenter.service.TelegramBotService.onUpdateReceived(..)) || "
            + "execution(void com.taskcenter.service.TelegramBotService.sendMessage*(..)) || "
            + "execution(void com.taskcenter.service.TelegramNotificationService.send*(..))")
    public Object telegramDelivery(ProceedingJoinPoint call) throws Throwable {
        return controls.enabled(Key.TELEGRAM) && !controls.enabled(Key.MAINTENANCE) ? call.proceed() : null;
    }

    @Around("execution(void com.taskcenter.service.EmailService.processPendingJobs(..))")
    public Object emailQueue(ProceedingJoinPoint call) throws Throwable {
        return controls.enabled(Key.EMAIL) ? call.proceed() : null;
    }

    @Around("execution(* com.taskcenter.service.EmailService.sendInvitationEmailDirect(..))")
    public Object invitationEmail(ProceedingJoinPoint call) throws Throwable {
        return controls.enabled(Key.EMAIL) ? call.proceed()
                : new EmailDeliveryResult(EmailDeliveryStatus.SKIPPED, "Email yuborish o‘chirilgan");
    }

    @Around("execution(* com.taskcenter.service.EmailService.sendTestEmail(..))")
    public Object testEmail(ProceedingJoinPoint call) throws Throwable {
        return controls.enabled(Key.EMAIL) ? call.proceed()
                : new TestEmailResponse(false, "SKIPPED", "Email yuborish o‘chirilgan");
    }

    private void require(Key key) {
        if (!controls.enabled(key)) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Funksiya vaqtincha o‘chirilgan");
        }
    }
}
