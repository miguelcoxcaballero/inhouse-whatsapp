package com.inhouse.whatsapp;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import com.inhouse.services.updater.NativeUpdates;
import com.inhouse.services.updater.UpdateActivity;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class MainActivity extends Activity {
    private static final int PAPER = 0xfff6f5ee;
    private static final int WHITE = 0xfffefdf8;
    private static final int INK = 0xff18382f;
    private static final int MUTED = 0xff4b6158;
    private static final int LIME = 0xffddf1aa;
    private static final int BORDER = 0xffd7dfd2;
    private static final int FILE_RESULT = 41;

    private final EnumMap<Provider, WebView> web = new EnumMap<>(Provider.class);
    private final EnumMap<Provider, String> errors = new EnumMap<>(Provider.class);
    private FolderStore store;
    private NativeUpdates updates;
    private LinearLayout root;
    private LinearLayout tabs;
    private FrameLayout body;
    private Provider current;
    private String folder = null;
    private ValueCallback<Uri[]> fileResult;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::goBack);
        }
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        getWindow().setStatusBarColor(PAPER);
        getWindow().setNavigationBarColor(PAPER);
        store = new FolderStore(this);
        updates = new NativeUpdates(this);
        root = column();
        root.setBackgroundColor(PAPER);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 35) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            }
            return insets;
        });
        LinearLayout header = row();
        header.setPadding(dp(20), dp(12), dp(14), dp(12));
        TextView wordmark = label("Inhouse", 24, INK, true);
        header.addView(wordmark, weighted());
        TextView settings = action("Ajustes", false, this::settings);
        header.addView(settings);
        root.addView(header);
        tabs = row();
        tabs.setPadding(dp(12), 0, dp(12), dp(8));
        root.addView(tabs);
        body = new FrameLayout(this);
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        if (state != null) {
            folder = state.getString("folder");
            String page = state.getString("provider");
            if (page != null) current = Provider.fromName(page);
        }
        if (!openFromNotification(getIntent())) display(null);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        openFromNotification(intent);
    }

    private boolean openFromNotification(Intent intent) {
        String provider = intent.getStringExtra("provider");
        if (provider == null) return false;
        intent.removeExtra("provider");
        current = Provider.fromName(provider);
        display(null);
        return true;
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("folder", folder);
        if (current != null) state.putString("provider", current.name());
    }

    @Override protected void onResume() {
        super.onResume();
        if (current != null && web.containsKey(current)) web.get(current).onResume();
        updates.onResumed(this);
    }

    @Override protected void onPause() {
        if (current != null && web.containsKey(current)) web.get(current).onPause();
        updates.onPaused(this);
        CookieManager.getInstance().flush();
        super.onPause();
    }

    @Override protected void onDestroy() {
        updates.onDestroyed(this);
        body.removeAllViews();
        for (WebView browser : web.values()) browser.destroy();
        if (fileResult != null) fileResult.onReceiveValue(null);
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        goBack();
    }

    private void goBack() {
        if (current != null && web.containsKey(current) && web.get(current).canGoBack()) {
            web.get(current).goBack();
        } else if (current != null) {
            select(null, null);
        } else if (folder != null) {
            folder = null;
            display(null);
        } else {
            super.onBackPressed();
        }
    }

    private void select(Provider provider, String url) {
        if (current != null && current != provider && web.containsKey(current)) web.get(current).onPause();
        current = provider;
        display(url);
    }

    private void display(String url) {
        tabs.removeAllViews();
        tab("Carpetas", null);
        tab("WhatsApp Web", Provider.WHATSAPP);
        tab("Chats de terceros", Provider.TELEGRAM);
        body.removeAllViews();
        if (current == null) showFolders();
        else showWeb(current, url);
    }

    private void tab(String name, Provider provider) {
        TextView item = action(name, current == provider, () -> select(provider, null));
        item.setTextSize(13);
        item.setGravity(Gravity.CENTER);
        item.setPadding(dp(4), dp(8), dp(4), dp(8));
        item.setSelected(current == provider);
        LinearLayout.LayoutParams layout = weighted();
        layout.setMargins(dp(2), 0, dp(2), 0);
        tabs.addView(item, layout);
    }

    private void showFolders() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout page = column();
        page.setPadding(dp(18), dp(8), dp(18), dp(28));
        scroll.addView(page);
        body.addView(scroll);
        LinearLayout hero = column();
        hero.setPadding(dp(20), dp(20), dp(20), dp(18));
        hero.setBackground(box(INK, 22, 0));
        hero.addView(label("Carpetas", 34, WHITE, true));
        TextView description = label("Organiza tus accesos a chats y grupos de WhatsApp y Telegram.", 15,
            0xffdeebe1, false);
        description.setPadding(0, dp(5), 0, dp(15));
        hero.addView(description);
        TextView add = action("+ Añadir chat", true, () -> editEntry(null, Provider.WHATSAPP, ""));
        hero.addView(add);
        page.addView(hero);

        LinearLayout heading = row();
        heading.setPadding(dp(3), dp(18), 0, dp(5));
        heading.addView(label("Mis carpetas", 19, INK, true), weighted());
        heading.addView(action("+ Nueva", false, () -> editFolder(null)));
        page.addView(heading);

        HorizontalScrollView shortcuts = new HorizontalScrollView(this);
        shortcuts.setHorizontalScrollBarEnabled(false);
        LinearLayout choices = row();
        choices.addView(folderChip("Todos", null));
        choices.addView(folderChip("Sin carpeta", ""));
        for (var item : store.folders.entrySet()) choices.addView(folderChip(item.getValue(), item.getKey()));
        shortcuts.addView(choices);
        page.addView(shortcuts);

        if (folder != null && !folder.isEmpty() && store.folders.containsKey(folder)) {
            page.addView(action("Editar carpeta", false, () -> editFolder(folder)));
        }

        int count = 0;
        for (FolderStore.Entry entry : store.entries) {
            if (folder != null && !folder.equals(entry.folder())) continue;
            page.addView(entryRow(entry));
            count++;
        }
        if (count == 0) {
            TextView empty = label("Aún no hay chats en esta vista.", 15, MUTED, false);
            empty.setPadding(dp(4), dp(22), dp(4), dp(8));
            page.addView(empty);
        }
    }

    private TextView folderChip(String name, String id) {
        TextView chip = action(name, java.util.Objects.equals(folder, id), () -> {
            folder = id;
            display(null);
        });
        LinearLayout.LayoutParams spacing = new LinearLayout.LayoutParams(-2, -2);
        spacing.setMargins(0, 0, dp(6), 0);
        chip.setLayoutParams(spacing);
        chip.setSelected(java.util.Objects.equals(folder, id));
        return chip;
    }

    private View entryRow(FolderStore.Entry entry) {
        LinearLayout card = row();
        card.setBackground(box(WHITE, 16, BORDER));
        card.setPadding(dp(12), dp(5), dp(4), dp(5));
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(-1, -2);
        cardParams.topMargin = dp(8);
        card.setLayoutParams(cardParams);
        TextView mark = label(entry.provider() == Provider.WHATSAPP ? "W" : "T", 17, INK, true);
        mark.setGravity(Gravity.CENTER);
        mark.setBackground(box(entry.provider() == Provider.WHATSAPP ? LIME : 0xffdce9f2, 14, 0));
        card.addView(mark, new LinearLayout.LayoutParams(dp(42), dp(42)));
        LinearLayout info = column();
        info.setPadding(dp(11), dp(6), dp(3), dp(6));
        info.setMinimumHeight(dp(48));
        info.addView(label(entry.label(), 16, INK, true));
        String folderName = store.folders.get(entry.folder());
        info.addView(label(entry.provider().label + (folderName == null ? "" : " · " + folderName), 13, MUTED, false));
        info.setOnClickListener(v -> openEntry(entry));
        info.setFocusable(true);
        card.addView(info, weighted());
        TextView edit = action("Editar", false, () -> editEntry(entry, entry.provider(), entry.url()));
        edit.setContentDescription("Editar " + entry.label());
        card.addView(edit);
        return card;
    }

    private void openEntry(FolderStore.Entry entry) {
        Uri uri = Uri.parse(entry.url());
        if (entry.provider().allows(uri)) select(entry.provider(), entry.url());
        else if (Provider.https(uri) && "chat.whatsapp.com".equals(uri.getHost())) openExternal(uri);
    }

    private void editFolder(String id) {
        EditText name = field("Nombre", id == null ? "" : store.folders.get(id), 60);
        LinearLayout form = form();
        form.addView(name);
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
            .setTitle(id == null ? "Nueva carpeta" : "Editar carpeta").setView(form)
            .setNegativeButton("Cancelar", null).setPositiveButton("Guardar", null);
        if (id != null) builder.setNeutralButton("Eliminar", (dialog, which) -> new AlertDialog.Builder(this)
            .setTitle("Eliminar carpeta").setMessage("Los accesos pasarán a «Sin carpeta».")
            .setNegativeButton("Cancelar", null).setPositiveButton("Eliminar", (confirm, button) -> {
                store.deleteFolder(id);
                folder = null;
                display(null);
            }).show());
        AlertDialog dialog = builder.create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String value = name.getText().toString().trim();
            if (value.isEmpty()) { name.setError("Escribe un nombre"); return; }
            if (id == null) folder = store.newFolder(value);
            else { store.folders.put(id, value); store.persist(); }
            display(null);
            dialog.dismiss();
        });
    }

    private void editEntry(FolderStore.Entry entry, Provider defaultProvider, String initialLink) {
        LinearLayout form = form();
        EditText name = field("Nombre del chat o grupo", entry == null ? "" : entry.label(), 80);
        form.addView(name);
        Spinner providers = selector(form, "Servicio", java.util.Arrays.asList("WhatsApp", "Telegram"), defaultProvider.ordinal());
        providers.setEnabled(entry == null);
        EditText link = field("Número, usuario o enlace de invitación", initialLink, 2048);
        form.addView(link);
        TextView examples = label("WhatsApp · número internacional o invitación\nTelegram · @usuario o enlace t.me", 13, MUTED, false);
        examples.setPadding(0, dp(5), 0, dp(12));
        form.addView(examples);
        List<String> folderIds = new ArrayList<>();
        List<String> folderNames = new ArrayList<>();
        folderIds.add("");
        folderNames.add("Sin carpeta");
        for (var item : store.folders.entrySet()) {
            folderIds.add(item.getKey());
            folderNames.add(item.getValue());
        }
        String chosenFolder = entry == null ? folder : entry.folder();
        Spinner folders = selector(form, "Carpeta", folderNames, Math.max(0, folderIds.indexOf(chosenFolder)));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
            .setTitle(entry == null ? "Añadir chat o grupo" : "Editar acceso").setView(scroll)
            .setNegativeButton("Cancelar", null).setPositiveButton("Guardar", null);
        if (entry != null) builder.setNeutralButton("Eliminar", (dialog, which) -> new AlertDialog.Builder(this)
            .setMessage("¿Eliminar este acceso de Inhouse?").setNegativeButton("Cancelar", null)
            .setPositiveButton("Eliminar", (confirm, button) -> { store.delete(entry); display(null); }).show());
        AlertDialog dialog = builder.create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String title = name.getText().toString().trim();
            if (title.isEmpty()) { name.setError("Escribe un nombre"); return; }
            Provider provider = Provider.values()[providers.getSelectedItemPosition()];
            String input = link.getText().toString().trim();
            String url = entry != null && input.equals(entry.url()) ? entry.url() : provider.normalize(input);
            if (url.isEmpty()) { link.setError("Enlace o número no válido para " + provider.label); return; }
            String folderId = folderIds.get(folders.getSelectedItemPosition());
            store.put(new FolderStore.Entry(entry == null ? UUID.randomUUID().toString() : entry.id(),
                title, provider, url, folderId));
            folder = folderId.isEmpty() ? null : folderId;
            select(null, null);
            dialog.dismiss();
        });
    }

    private void showWeb(Provider provider, String url) {
        LinearLayout pane = column();
        pane.setBackgroundColor(WHITE);
        body.addView(pane, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout toolbar = row();
        toolbar.setPadding(dp(12), 0, dp(8), 0);
        TextView title = label(provider.label + " Web", 15, INK, true);
        toolbar.addView(title, weighted());
        WebView browser = web.get(provider);
        boolean fresh = browser == null;
        if (fresh) {
            browser = newWebView(provider);
            web.put(provider, browser);
        }
        WebView active = browser;
        toolbar.addView(action("Guardar", false, () -> {
            String location = active.getUrl();
            String normalized = location == null ? "" : provider.normalize(location);
            editEntry(null, provider, normalized.isEmpty() ? "" : location);
        }));
        toolbar.addView(action("⋯", false, () -> webOptions(provider, active)));
        toolbar.getChildAt(toolbar.getChildCount() - 1).setContentDescription("Opciones de " + provider.label);
        pane.addView(toolbar);
        if (active.getParent() instanceof android.view.ViewGroup old) old.removeView(active);
        pane.addView(active, new LinearLayout.LayoutParams(-1, 0, 1));
        active.onResume();
        if (url != null || fresh) load(provider, active, url == null ? provider.home : url);
        else if (errors.containsKey(provider)) showWebError(provider, active);
    }

    private WebView newWebView(Provider provider) {
        WebView browser = new WebView(this);
        browser.setBackgroundColor(WHITE);
        WebSettings config = browser.getSettings();
        config.setJavaScriptEnabled(true);
        config.setDomStorageEnabled(true);
        config.setAllowFileAccess(false);
        config.setAllowContentAccess(false);
        config.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        config.setMediaPlaybackRequiresUserGesture(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(browser, false);
        if (provider == Provider.WHATSAPP) {
            Matcher chrome = Pattern.compile("Chrome/([0-9.]+)").matcher(config.getUserAgentString());
            if (chrome.find()) config.setUserAgentString("Mozilla/5.0 (X11; Linux x86_64) "
                + "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/" + chrome.group(1) + " Safari/537.36");
            config.setUseWideViewPort(true);
            config.setLoadWithOverviewMode(true);
            config.setBuiltInZoomControls(true);
            config.setDisplayZoomControls(false);
        }
        browser.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                    FileChooserParams params) {
                if (fileResult != null) fileResult.onReceiveValue(null);
                fileResult = callback;
                try {
                    startActivityForResult(params.createIntent().addCategory(Intent.CATEGORY_OPENABLE), FILE_RESULT);
                } catch (android.content.ActivityNotFoundException error) {
                    fileResult = null;
                    callback.onReceiveValue(null);
                }
                return true;
            }
        });
        browser.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (provider.allows(uri)) return false;
                if (!request.isForMainFrame()) return !"https".equals(uri.getScheme());
                if (request.hasGesture() && Provider.https(uri)) openExternal(uri);
                return true;
            }

            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (!request.isForMainFrame()) return;
                errors.put(provider, request.getUrl().toString());
                if (current == provider) showWebError(provider, view);
            }

            @Override public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
                if (view.getParent() instanceof android.view.ViewGroup parent) parent.removeView(view);
                web.remove(provider);
                view.destroy();
                if (current == provider && !isFinishing()) display(null);
                return true;
            }
        });
        return browser;
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != FILE_RESULT || fileResult == null) return;
        Uri[] received = WebChromeClient.FileChooserParams.parseResult(result, data);
        if (received != null) {
            List<Uri> content = new ArrayList<>();
            for (Uri item : received) if ("content".equals(item.getScheme())) content.add(item);
            received = content.isEmpty() ? null : content.toArray(new Uri[0]);
        }
        fileResult.onReceiveValue(received);
        fileResult = null;
    }

    private void load(Provider provider, WebView browser, String url) {
        if (!provider.allows(Uri.parse(url))) return;
        errors.remove(provider);
        browser.loadUrl(url);
    }

    private void webOptions(Provider provider, WebView browser) {
        String[] options = {"Inicio de " + provider.label, "Recargar", "Abrir en el navegador"};
        new AlertDialog.Builder(this).setTitle(provider.label + " Web").setItems(options, (dialog, choice) -> {
            if (choice == 0) load(provider, browser, provider.home);
            if (choice == 1) load(provider, browser, browserUrl(provider, browser));
            if (choice == 2) openExternal(Uri.parse(browserUrl(provider, browser)));
        }).show();
    }

    private String browserUrl(Provider provider, WebView browser) {
        String location = browser.getUrl();
        return location != null && provider.allows(Uri.parse(location)) ? location : provider.home;
    }

    private void showWebError(Provider provider, WebView browser) {
        String url = errors.remove(provider);
        if (url == null || isFinishing()) return;
        new AlertDialog.Builder(this).setTitle("No se pudo cargar " + provider.label + " Web")
            .setNegativeButton("Cerrar", null)
            .setNeutralButton("Navegador", (dialog, which) -> openExternal(Uri.parse(provider.home)))
            .setPositiveButton("Reintentar", (dialog, which) -> load(provider, browser, url)).show();
    }

    private void openExternal(Uri uri) {
        if (!Provider.https(uri)) return;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE));
        } catch (android.content.ActivityNotFoundException error) {
            Toast.makeText(this, "Android no encontró una app para abrir el enlace.", Toast.LENGTH_SHORT).show();
        }
    }

    private void settings() {
        new AlertDialog.Builder(this).setTitle("Ajustes")
            .setItems(new String[]{"Notificaciones", "Actualizaciones"}, (dialog, selected) -> {
                if (selected == 0) notifications();
                else startActivity(new Intent(this, UpdateActivity.class).putExtra("settings", true));
            }).show();
    }

    private void notifications() {
        var privacy = getSharedPreferences("privacy", MODE_PRIVATE);
        var manager = getSystemService(NotificationManager.class);
        boolean access = manager.isNotificationListenerAccessGranted(new ComponentName(this, ChatNotifications.class));
        LinearLayout panel = form();
        panel.addView(label("Inhouse puede mostrar copias de los avisos que reciban WhatsApp y Telegram instalados. "
            + "El permiso de Android da acceso a las notificaciones del dispositivo. Inhouse solo procesa los avisos de estas dos apps.",
            15, MUTED, false));
        CheckBox mirror = new CheckBox(this);
        mirror.setText("Mostrar notificaciones en Inhouse");
        mirror.setChecked(ChatNotifications.enabled(this));
        CheckBox previews = new CheckBox(this);
        previews.setText("Mostrar texto del mensaje");
        previews.setChecked(privacy.getBoolean("previews", false));
        previews.setEnabled(mirror.isChecked());
        mirror.setOnCheckedChangeListener((view, enabled) -> previews.setEnabled(enabled));
        panel.addView(mirror);
        panel.addView(previews);
        panel.addView(action(access ? "Gestionar acceso de Android" : "Conceder acceso de Android", false, () ->
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))));
        new AlertDialog.Builder(this).setTitle("Notificaciones").setView(panel).setNegativeButton("Cancelar", null)
            .setPositiveButton("Guardar", (dialog, which) -> {
                privacy.edit().putBoolean("mirror", mirror.isChecked()).putBoolean("previews", previews.isChecked()).apply();
                if (!mirror.isChecked()) manager.cancelAll();
                else if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 7);
                }
            }).show();
    }

    private Spinner selector(LinearLayout form, String title, List<String> values, int index) {
        TextView heading = label(title, 14, MUTED, true);
        heading.setPadding(0, dp(9), 0, 0);
        form.addView(heading);
        Spinner spinner = new Spinner(this);
        int id = View.generateViewId();
        spinner.setId(id);
        heading.setLabelFor(id);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, values);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setMinimumHeight(dp(48));
        spinner.setAdapter(adapter);
        spinner.setSelection(index);
        form.addView(spinner, new LinearLayout.LayoutParams(-1, -2));
        return spinner;
    }

    private EditText field(String hint, String value, int length) {
        EditText text = new EditText(this);
        text.setHint(hint);
        text.setSingleLine(true);
        text.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(length)});
        text.setText(value);
        return text;
    }

    private LinearLayout form() {
        LinearLayout form = column();
        form.setPadding(dp(22), dp(12), dp(22), dp(10));
        return form;
    }

    private LinearLayout row() {
        LinearLayout layout = new LinearLayout(this);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout.LayoutParams weighted() {
        return new LinearLayout.LayoutParams(0, -2, 1);
    }

    private TextView label(String words, int size, int color, boolean bold) {
        TextView text = new TextView(this);
        text.setText(words);
        text.setTextSize(size);
        text.setTextColor(color);
        if (bold) text.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return text;
    }

    private TextView action(String words, boolean accent, Runnable run) {
        TextView text = label(words, 14, INK, true);
        text.setPadding(dp(12), dp(8), dp(12), dp(8));
        text.setMinHeight(dp(48));
        text.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable shape = box(accent ? LIME : Color.TRANSPARENT, 15, accent ? 0 : BORDER);
        text.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x2918382f), shape, box(Color.WHITE, 15, 0)));
        text.setFocusable(true);
        text.setOnClickListener(view -> run.run());
        return text;
    }

    private GradientDrawable box(int color, int radius, int stroke) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        if (stroke != 0) shape.setStroke(dp(1), stroke);
        return shape;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
