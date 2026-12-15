package vn.t3tarot.api.identity.profile.entity;

public record AvatarSelection(String selectedCode) {

    @Override
    public String toString() {
        return "AvatarSelection[selected=" + (selectedCode != null) + "]";
    }
}
