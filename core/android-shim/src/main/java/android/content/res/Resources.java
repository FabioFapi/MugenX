package android.content.res;

public class Resources {
    public static final Resources INSTANCE = new Resources();

    public static Resources getSystem() {
        return INSTANCE;
    }

    public static class NotFoundException extends RuntimeException {
        public NotFoundException() {
        }

        public NotFoundException(String name) {
            super(name);
        }
    }
}
