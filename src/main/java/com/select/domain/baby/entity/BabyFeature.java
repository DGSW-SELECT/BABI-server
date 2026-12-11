package com.select.domain.baby.entity;

import com.fasterxml.jackson.annotation.JsonCreator;

public enum BabyFeature {
    GROWTH, CARE, VOICE, HANDOVER, VACCINATION, REPORT;

    public String readPermission() {
        return name() + "_READ";
    }

    public String writePermission() {
        return name() + "_WRITE";
    }

    public static String legacyPermission(String permission) {
        return switch (permission) {
            case "VOICE_READ", "HANDOVER_READ" -> CARE.readPermission();
            case "VOICE_WRITE", "HANDOVER_WRITE" -> CARE.writePermission();
            default -> permission;
        };
    }

    public static boolean legacyMembershipAllows(String permission) {
        return GROWTH.readPermission().equals(permission) || GROWTH.writePermission().equals(permission);
    }

    public enum Level {
        NONE, READ, WRITE;

        @JsonCreator
        public static Level fromJson(String value) {
            return valueOf(value);
        }
    }
}
