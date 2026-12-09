package vn.t3tarot.api.content.kbadmin.entity;

import vn.t3tarot.api.content.kbadmin.enumeration.ContentVersionStatus;

public record LockedVersion(int id, String label, ContentVersionStatus status) {
}
