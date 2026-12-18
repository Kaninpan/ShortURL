package project.shorturl.messaging;

public record EmailNotification(Type type, String recipient, String token) {

    public enum Type {
        VERIFY_ACCOUNT,
        VERIFY_EMAIL_CHANGE,
        RESET_PASSWORD
    }
}
