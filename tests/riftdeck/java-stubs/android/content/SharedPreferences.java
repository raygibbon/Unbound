package android.content;

/** Minimal host test surface; Android supplies the actual implementation. */
public interface SharedPreferences {
    interface OnSharedPreferenceChangeListener { }
    java.util.Map<String, ?> getAll();
    String getString(String key, String fallback);
    int getInt(String key, int fallback);
    boolean getBoolean(String key, boolean fallback);
    Editor edit();
    interface Editor {
        Editor putString(String key, String value);
        Editor putInt(String key, int value);
        Editor putLong(String key, long value);
        Editor putBoolean(String key, boolean value);
        Editor remove(String key);
        void apply();
    }
}
