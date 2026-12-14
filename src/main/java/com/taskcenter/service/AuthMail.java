package com.taskcenter.service;

import com.taskcenter.model.EmailJob;
import org.springframework.context.i18n.LocaleContextHolder;

import java.util.Locale;

import static org.springframework.web.util.HtmlUtils.htmlEscape;

/** The localized subject travels with the job, even when a different worker delivers it. */
final class AuthMail {
    static final String WELCOME = "email/auth_welcome";
    private static final String CODE_EN = "Your verification code";
    private static final String LINK_EN = "Verify your email";
    private static final String WELCOME_EN = "Welcome to Choylashamiz!";

    private AuthMail() {}

    private static boolean english() {
        return "en".equals(LocaleContextHolder.getLocale().getLanguage());
    }

    static String subject(GmailChallengeService.Method method) {
        if (method == GmailChallengeService.Method.CODE) return english() ? CODE_EN : "Tasdiqlash kodingiz";
        return english() ? LINK_EN : "Pochtangizni tasdiqlang";
    }

    static EmailJob welcomeJob(String address, String userId) {
        return EmailJob.builder().toEmail(address).templateName(WELCOME).templateData(userId)
                .subject(english() ? WELCOME_EN : "Choylashamizga xush kelibsiz!").maxAttempts(1).build();
    }

    static GmailChallengeDelivery.Message welcome(String subject, String name, long number) {
        boolean en = WELCOME_EN.equals(subject);
        String greeting = en ? "Hello, " + htmlEscape(name) + "! We’re delighted to start something good together."
                : "Salom, " + htmlEscape(name) + "! Siz bilan birga yaxshi ishlarni boshlashdan xursandmiz.";
        return layout(subject, en, "<p>" + greeting + "</p><p>"
                + (en ? "Your user number" : "Sizning foydalanuvchi tartib raqamingiz")
                + "</p><div style='font:42px Georgia,serif;color:#e8c77a'>#"
                + String.format(Locale.ROOT, "%06d", number) + "</div><p>"
                + (en ? "Your ideas have a place to grow." : "G‘oyalaringizga joy tayyor.") + "</p>");
    }

    static GmailChallengeDelivery.Message challenge(String subject, boolean code, String value) {
        boolean en = (code ? CODE_EN : LINK_EN).equals(subject);
        String content;
        if (code) {
            content = "<p>" + (en ? "Hello! Enter this one-time code to continue."
                    : "Salom! Davom etish uchun quyidagi bir martalik kodni kiriting.")
                    + "</p><div style='font:36px Georgia,serif;letter-spacing:.14em;color:#e8c77a;padding:18px 0'>"
                    + htmlEscape(value) + "</div><p>" + (en
                    ? "This code is valid for 10 minutes. Do not share it with anyone."
                    : "Kod 10 daqiqa amal qiladi. Uni hech kimga bermang.") + "</p>";
        } else {
            content = "<p>" + (en ? "Hello! Open this link in the browser where you started verification."
                    : "Salom! Havolani tasdiqlashni boshlagan brauzeringizda oching.")
                    + "</p><a style='display:block;background:#e8c77a;color:#17130c;text-decoration:none;"
                    + "padding:13px 18px;font-weight:bold;text-align:center;border-radius:3px;margin:22px 0' href=\""
                    + htmlEscape(value) + "\">" + (en ? "Verify email" : "Pochtani tasdiqlash") + "</a><p>"
                    + (en ? "This link is valid for 10 minutes." : "Havola 10 daqiqa amal qiladi.") + "</p>";
        }
        return layout(en ? subject : (code ? "Tasdiqlash kodingiz" : "Pochtangizni tasdiqlang"), en, content);
    }

    private static GmailChallengeDelivery.Message layout(String subject, boolean en, String content) {
        String html = """
                <!doctype html><html lang="%s"><head><meta charset="utf-8">
                <meta name="viewport" content="width=device-width,initial-scale=1">
                <style>@media(max-width:760px){.mail{padding:20px!important}.mail h2{font-size:30px!important}}</style>
                </head><body style="margin:0;background:#10100e;padding:24px">
                <div class="mail" style="max-width:456px;margin:auto;background:#181711;border:1px solid #75613b;padding:26px;box-shadow:0 18px 45px #0006;font:16px/1.5 Arial,sans-serif;color:#f8f1df;overflow-wrap:anywhere">
                <div style="font-size:12px;letter-spacing:.12em;color:#e8c77a;padding-bottom:18px;border-bottom:1px solid #55482f">CHOY ✦ LASHAMIZ</div>
                <h2 style="font:34px/1.08 Georgia,serif;letter-spacing:-.03em;margin:12px 0 18px;color:#f8f1df">%s</h2>
                %s
                <div style="border-top:1px solid #55482f;padding-top:15px;color:#c8bda7;font-size:12px">%s<br><br>© Choylashamiz</div>
                </div></body></html>
                """.formatted(en ? "en" : "uz", htmlEscape(subject), content, en
                ? "If you didn’t make this request, you can ignore this email."
                : "Agar bu so‘rov sizga tegishli bo‘lmasa, xatni e’tiborsiz qoldiring.");
        return new GmailChallengeDelivery.Message(subject, html);
    }
}
