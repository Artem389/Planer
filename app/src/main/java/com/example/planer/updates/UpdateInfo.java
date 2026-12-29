package com.example.planer.updates;

import org.json.JSONException;
import org.json.JSONObject;

public final class UpdateInfo {
    public final int versionCode;
    public final String versionName;
    public final String apkUrl;
    public final String releaseUrl;
    public final String sha256;
    public final String notes;

    private UpdateInfo(int versionCode, String versionName, String apkUrl,
                       String releaseUrl, String sha256, String notes) {
        this.versionCode = versionCode;
        this.versionName = versionName;
        this.apkUrl = apkUrl;
        this.releaseUrl = releaseUrl;
        this.sha256 = sha256;
        this.notes = notes;
    }

    public static UpdateInfo fromJson(String body) throws JSONException {
        JSONObject object = new JSONObject(body);
        int versionCode = object.optInt("versionCode", 0);
        String versionName = object.optString("versionName", "").trim();
        String apkUrl = object.optString("apkUrl", "").trim();
        if (versionCode <= 0 || versionName.isEmpty() || !apkUrl.startsWith("https://")) {
            throw new JSONException("В файле обновления нет обязательных полей");
        }
        return new UpdateInfo(
                versionCode,
                versionName,
                apkUrl,
                object.optString("releaseUrl", "").trim(),
                object.optString("sha256", "").trim(),
                object.optString("notes", "").trim());
    }
}
