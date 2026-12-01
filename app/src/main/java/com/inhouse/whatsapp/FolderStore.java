package com.inhouse.whatsapp;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class FolderStore {
    record Entry(String id, String label, Provider provider, String url, String folder) {}
    final Map<String, String> folders = new LinkedHashMap<>();
    final List<Entry> entries = new ArrayList<>();
    private final SharedPreferences preferences;

    FolderStore(Context context) {
        preferences = context.getSharedPreferences("folders", Context.MODE_PRIVATE);
        try {
            JSONObject data = new JSONObject(preferences.getString("data", "{}"));
            JSONArray savedFolders = data.optJSONArray("folders");
            JSONArray savedEntries = data.optJSONArray("entries");
            if (savedFolders != null) {
                for (int i = 0; i < savedFolders.length(); i++) {
                    JSONObject item = savedFolders.getJSONObject(i);
                    folders.put(item.getString("id"), item.getString("label"));
                }
            }
            if (savedEntries != null) {
                for (int i = 0; i < savedEntries.length(); i++) {
                    JSONObject item = savedEntries.getJSONObject(i);
                    entries.add(new Entry(item.getString("id"), item.getString("label"),
                        Provider.fromName(item.getString("provider")), item.getString("url"),
                        item.getString("folder")));
                }
            }
        } catch (JSONException error) {
            android.util.Log.w("InhouseFolders", "Could not read all saved folders", error);
        }
    }

    String newFolder(String label) {
        String id = UUID.randomUUID().toString();
        folders.put(id, label);
        persist();
        return id;
    }

    void deleteFolder(String folder) {
        folders.remove(folder);
        entries.replaceAll(entry -> folder.equals(entry.folder())
            ? new Entry(entry.id(), entry.label(), entry.provider(), entry.url(), "") : entry);
        persist();
    }

    void put(Entry entry) {
        for (int i = 0; i < entries.size(); i++) {
            if (entry.id().equals(entries.get(i).id())) {
                entries.set(i, entry);
                persist();
                return;
            }
        }
        entries.add(entry);
        persist();
    }

    void delete(Entry entry) {
        entries.remove(entry);
        persist();
    }

    void persist() {
        try {
            JSONArray folderArray = new JSONArray();
            for (Map.Entry<String, String> folder : folders.entrySet()) {
                folderArray.put(new JSONObject().put("id", folder.getKey()).put("label", folder.getValue()));
            }
            JSONArray entryArray = new JSONArray();
            for (Entry entry : entries) {
                entryArray.put(new JSONObject().put("id", entry.id()).put("label", entry.label())
                    .put("provider", entry.provider().name()).put("url", entry.url()).put("folder", entry.folder()));
            }
            preferences.edit().putString("data",
                new JSONObject().put("folders", folderArray).put("entries", entryArray).toString()).apply();
        } catch (JSONException error) {
            throw new IllegalStateException(error);
        }
    }
}
