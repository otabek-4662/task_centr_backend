package com.taskcenter.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.i18n.LocaleContextHolder;

import java.util.Locale;

import static com.taskcenter.service.GmailChallengeService.Method.CODE;
import static com.taskcenter.service.GmailChallengeService.Method.LINK;
import static org.assertj.core.api.Assertions.assertThat;

class AuthMailTest {
    @AfterEach void clearLocale() { LocaleContextHolder.resetLocaleContext(); }

    @ParameterizedTest
    @ValueSource(strings = {"uz", "en"})
    void localizedMailSurvivesWorkerLocaleAndOnlyWelcomeIncludesNumber(String language) {
        LocaleContextHolder.setLocale(Locale.forLanguageTag(language));
        var code = AuthMail.subject(CODE);
        var link = AuthMail.subject(LINK);
        var job = AuthMail.welcomeJob("fixture@example.invalid", "fixture");
        LocaleContextHolder.setLocale(language.equals("en") ? Locale.forLanguageTag("uz") : Locale.ENGLISH);
        String duration = language.equals("en") ? "10 minutes" : "10 daqiqa";
        String lang = "lang=\"" + language + "\"";
        assertThat(AuthMail.challenge(code, true, "012345").html()).contains(lang, duration, "012345")
                .doesNotContain("#000128", "href=");
        assertThat(AuthMail.challenge(link, false, "https://example.invalid/auth/verify#flow=a&proof=b").html())
                .contains(lang, duration, "href=\"https://example.invalid/auth/verify#flow=a&amp;proof=b\"")
                .doesNotContain("#000128");
        assertThat(AuthMail.welcome(job.getSubject(), "<Aziza>", 128).html())
                .contains(lang, "&lt;Aziza&gt;", "#000128").doesNotContain("<Aziza>", "proof=", duration);
    }
}
