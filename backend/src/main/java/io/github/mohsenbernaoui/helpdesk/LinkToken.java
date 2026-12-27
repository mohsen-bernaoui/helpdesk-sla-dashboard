package io.github.mohsenbernaoui.helpdesk;

import java.security.SecureRandom;
import java.util.Base64;

/** The unguessable part of a customer's private link: whoever holds it may use it. */
public final class LinkToken {

    private static final SecureRandom RANDOM = new SecureRandom();

    private LinkToken() {
    }

    public static String random() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
