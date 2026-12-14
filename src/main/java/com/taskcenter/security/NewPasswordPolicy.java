package com.taskcenter.security;

import com.taskcenter.exception.BadRequestException;

import java.nio.charset.StandardCharsets;

public final class NewPasswordPolicy {
    public static final String MESSAGE = "Parol kamida 8 ta belgi, bitta bosh harf va bitta raqamdan iborat bo‘lishi kerak";

    private static final java.util.regex.Pattern COMPOSITION = java.util.regex.Pattern.compile("(?s)(?=.*\\p{Lu})(?=.*\\p{Nd}).*");

    private NewPasswordPolicy() {}

    public static void validate(String password) {
        if (password == null || password.codePointCount(0, password.length()) < 8
                || !COMPOSITION.matcher(password).matches()) {
            throw new BadRequestException(MESSAGE);
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BadRequestException("Parol 72 baytdan oshmasligi kerak");
        }
    }
}
