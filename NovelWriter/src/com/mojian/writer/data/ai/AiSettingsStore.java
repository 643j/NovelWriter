package com.mojian.writer.data.ai;

import android.content.Context;
import android.content.SharedPreferences;

import com.mojian.writer.model.AiProfile;

import java.util.List;

/**
 * Owns AI provider profiles and proofread preferences in private SharedPreferences.
 * Deliberately separate from backup SettingsSnapshot so API keys are never written
 * into exported JSON backups.
 */
public final class AiSettingsStore {
    private static final String PREFS_NAME = "mojian_ai_prefs";
    private static final String KEY_PROFILES = "ai_profiles_json";
    private static final String KEY_ACTIVE_ID = "ai_active_profile_id";
    private static final String KEY_CONSERVATIVE = "ai_conservative";
    private static final String KEY_EXTRA_PROMPT = "ai_extra_prompt";
    private static final String KEY_USER_TOUCHED = "ai_user_touched";

    private final SharedPreferences prefs;

    public AiSettingsStore(Context context) {
        this.prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public synchronized List<AiProfile> getProfiles() {
        if (!prefs.contains(KEY_PROFILES)) {
            List<AiProfile> starter = new java.util.ArrayList<>();
            AiProfile first = AiPresets.PRESETS.get(0).createProfile(newProfileId());
            starter.add(first);
            persistProfiles(starter);
            prefs.edit().putString(KEY_ACTIVE_ID, first.id).apply();
            return starter;
        }
        return AiJsonCodec.decodeProfiles(prefs.getString(KEY_PROFILES, ""));
    }

    public synchronized AiProfile getActiveProfile() {
        List<AiProfile> list = getProfiles();
        if (list.isEmpty()) return null;
        String activeId = prefs.getString(KEY_ACTIVE_ID, "");
        for (AiProfile p : list) {
            if (p.id != null && p.id.equals(activeId)) return p.copy();
        }
        return list.get(0).copy();
    }

    public synchronized String getActiveProfileId() {
        AiProfile active = getActiveProfile();
        return active == null ? "" : active.id;
    }

    public synchronized void saveProfile(AiProfile profile, boolean makeActive) {
        if (profile == null) return;
        AiProfile copy = profile.copy();
        if (copy.id == null || copy.id.trim().isEmpty()) copy.id = newProfileId();
        copy.temperature = AiProfile.clampTemperature(copy.temperature);
        copy.timeoutSeconds = AiProfile.clampTimeoutSeconds(copy.timeoutSeconds);
        List<AiProfile> list = getProfiles();
        boolean replaced = false;
        for (int i = 0; i < list.size(); i++) {
            if (copy.id.equals(list.get(i).id)) {
                list.set(i, copy);
                replaced = true;
                break;
            }
        }
        if (!replaced) list.add(copy);
        persistProfiles(list);
        prefs.edit().putBoolean(KEY_USER_TOUCHED, true).apply();
        String activeId = prefs.getString(KEY_ACTIVE_ID, "");
        boolean activeExists = false;
        for (AiProfile p : list) {
            if (p.id.equals(activeId)) {
                activeExists = true;
                break;
            }
        }
        if (makeActive || !activeExists) {
            prefs.edit().putString(KEY_ACTIVE_ID, copy.id).apply();
        }
    }

    public synchronized void setActiveProfileId(String id) {
        if (id != null && !id.isEmpty()) {
            prefs.edit().putString(KEY_ACTIVE_ID, id).putBoolean(KEY_USER_TOUCHED, true).apply();
        }
    }

    public synchronized void deleteProfile(String id) {
        if (id == null) return;
        List<AiProfile> list = getProfiles();
        for (int i = 0; i < list.size(); i++) {
            if (id.equals(list.get(i).id)) {
                list.remove(i);
                break;
            }
        }
        persistProfiles(list);
        if (id.equals(prefs.getString(KEY_ACTIVE_ID, ""))) {
            SharedPreferences.Editor e = prefs.edit();
            if (list.isEmpty()) e.remove(KEY_ACTIVE_ID);
            else e.putString(KEY_ACTIVE_ID, list.get(0).id);
            e.apply();
        }
    }

    public synchronized boolean isConservative() {
        return prefs.getBoolean(KEY_CONSERVATIVE, true);
    }

    public synchronized void setConservative(boolean conservative) {
        prefs.edit().putBoolean(KEY_CONSERVATIVE, conservative).apply();
    }

    public synchronized String getExtraPrompt() {
        String v = prefs.getString(KEY_EXTRA_PROMPT, "");
        return v == null ? "" : v;
    }

    public synchronized void setExtraPrompt(String extraPrompt) {
        prefs.edit().putString(KEY_EXTRA_PROMPT, extraPrompt == null ? "" : extraPrompt).apply();
    }

    public synchronized boolean isReady() {
        AiProfile p = getActiveProfile();
        if (p == null || !p.isReady()) return false;
        if (prefs.getBoolean(KEY_USER_TOUCHED, false)) return true;
        if (p.apiKey != null && !p.apiKey.trim().isEmpty()) return true;
        return isLocalEndpoint(p.baseUrl);
    }

    private static boolean isLocalEndpoint(String url) {
        if (url == null) return false;
        String u = url.trim().toLowerCase(java.util.Locale.US);
        return u.contains("127.0.0.1") || u.contains("localhost") || u.startsWith("http://192.168.")
                || u.startsWith("http://10.") || u.contains("[::1]");
    }

    private void persistProfiles(List<AiProfile> list) {
        prefs.edit().putString(KEY_PROFILES, AiJsonCodec.encodeProfiles(list)).apply();
    }

    private static String newProfileId() {
        return "ai_" + System.currentTimeMillis() + "_" + (System.nanoTime() & 0xFFFF);
    }
}
