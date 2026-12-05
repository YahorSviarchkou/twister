package com.twister.domain.shared;

import java.util.Arrays;

/**
 * A broken business rule. The message key and arguments become a localised message in the UI (see {@code
 * .claude/rules/i18n.md}).
 */
public class DomainException extends RuntimeException {

    private final String messageKey;
    private final transient Object[] args;

    public DomainException(String messageKey, Object... args) {
        super(messageKey + " " + Arrays.toString(args));
        this.messageKey = messageKey;
        this.args = args.clone();
    }

    public String messageKey() {
        return messageKey;
    }

    public Object[] args() {
        return args.clone();
    }
}
