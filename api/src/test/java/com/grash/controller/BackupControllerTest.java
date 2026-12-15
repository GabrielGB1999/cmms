package com.grash.controller;

import com.grash.model.OwnUser;
import com.grash.model.Role;
import com.grash.model.enums.RoleCode;
import com.grash.model.enums.RoleType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BackupControllerTest {

    @Test
    void onlyListedAdminsCanBackUp() {
        String[] allowed = {"owner@example.com", " Second@Example.com"};
        assertTrue(BackupController.canBackup(user(RoleCode.ADMIN, "owner@example.com"), allowed));
        assertTrue(BackupController.canBackup(user(RoleCode.ADMIN, "second@example.com"), allowed));
        // anyone who just signed up is ADMIN of their own company
        assertFalse(BackupController.canBackup(user(RoleCode.ADMIN, "stranger@example.com"), allowed));
        assertFalse(BackupController.canBackup(user(RoleCode.TECHNICIAN, "owner@example.com"), allowed));
        assertFalse(BackupController.canBackup(user(RoleCode.ADMIN, "owner@example.com"), new String[0]));
    }

    private static OwnUser user(RoleCode code, String email) {
        OwnUser user = new OwnUser();
        user.setEmail(email);
        user.setRole(Role.builder().code(code).roleType(RoleType.ROLE_CLIENT).build());
        return user;
    }

    @Test
    void acceptsPlainAbsolutePaths() {
        assertTrue(BackupController.isSafePath("/var/backups/atlas"));
        assertTrue(BackupController.isSafePath("/mnt/nas-1/atlas_backups.d/"));
    }

    @Test
    void rejectsRelativeTraversalAndShellCharacters() {
        for (String p : new String[]{null, "", "/", "relative/dir", "/var/../etc", "/var/./x", "/a/..",
                "/a b", "/a;rm -rf /", "/a$(id)", "/a`id`", "-x", "/a//b", "/a\nb", "/.hidden"}) {
            assertFalse(BackupController.isSafePath(p), String.valueOf(p));
        }
    }
}
