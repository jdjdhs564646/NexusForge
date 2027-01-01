package com.aicouncil.hall;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;

/** 主界面容器：纯原生三栏底部导航 + 文件与 APK 打开/安装入口。 */
public class MainActivity extends Activity {

    public static final int TAB_COUNCIL = 0, TAB_FILES = 1, TAB_SETTINGS = 2;
    public static final int REQ_EXPORT = 1001;
    private static CouncilEngine sEngine;
    private static Config sConfig;
    private static FileStore sStore;

    public android.os.Handler ui;
    public Config config;
    public FileStore store;
    public CouncilEngine engine;
    private Screen[] screens;
    private IconView[] tabIcons;
    private TextView[] tabLabels;
    private LinearLayout[] tabBoxes;
    private View[] tabTicks;
    private LinearLayout frame, navBar;
    private int currentTab = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.applyTheme(this);
        applyWindowBars();
        Window w = getWindow();
        ui = new android.os.Handler(android.os.Looper.getMainLooper());
        if (sConfig == null) sConfig = Config.load(getApplicationContext());
        if (sStore == null) sStore = new FileStore(getApplicationContext());
        config = sConfig; store = sStore;
        if (sEngine == null) sEngine = new CouncilEngine(getApplicationContext(), ui, config, store);
        engine = sEngine;


        LinearLayout root = Ui.vbox(this);
        root.setBackgroundColor(Ui.BG);
        frame = new LinearLayout(this);
        frame.setOrientation(LinearLayout.VERTICAL);
        root.addView(frame, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        View navLine = new View(this);
        navLine.setBackgroundColor(Ui.LINE);
        root.addView(navLine, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(1)));
        navBar = new LinearLayout(this);
        navBar.setOrientation(LinearLayout.HORIZONTAL);
        navBar.setBackgroundColor(Ui.NAV_BG);
        navBar.setElevation(0f);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(62));
        root.addView(navBar, nlp);

        screens = new Screen[]{new CouncilScreen(this), new FilesScreen(this), new SettingsScreen(this)};
        String[] icons = {"forum", "folder", "tune"};
        String[] labels = {"议事厅", "文件工坊", "模型与设置"};
        tabIcons = new IconView[3]; tabLabels = new TextView[3]; tabBoxes = new LinearLayout[3]; tabTicks = new View[3];
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            LinearLayout box = Ui.vbox(this);
            box.setGravity(Gravity.CENTER);
            box.setClickable(true);
            box.setFocusable(true);
            View tick = new View(this);
            tick.setBackgroundColor(0x00000000);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(Ui.dp(18), Ui.dp(2));
            tlp.setMargins(0, 0, 0, Ui.dp(5));
            box.addView(tick, tlp);
            IconView ic = new IconView(this).setIconPath(Icons.get(icons[i])).setColor(Ui.MUTED);
            ic.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(22), Ui.dp(22)));
            TextView lb = Ui.tv(this, labels[i], 11, Ui.MUTED, false);
            lb.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            llp.setMargins(0, Ui.dp(3), 0, 0);
            box.addView(ic); box.addView(lb, llp);
            box.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { selectTab(idx); } });
            navBar.addView(box, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));
            tabIcons[i] = ic; tabLabels[i] = lb; tabBoxes[i] = box; tabTicks[i] = tick;
        }
        setContentView(root);
        selectTab(savedInstanceState != null ? savedInstanceState.getInt("tab", 0) : 0);
        handleExternalIntent(getIntent());
    }

    public static Config getSharedConfig(Config fallback) {
        return sConfig != null ? sConfig : fallback;
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleExternalIntent(intent);
    }

    private void handleExternalIntent(Intent intent) {
        if (intent == null) return;
        final String installPid = intent.getStringExtra("install_pid");
        final String installRel = intent.getStringExtra("install_rel");
        final String openPid = intent.getStringExtra("open_pid");
        if (installPid != null && installRel != null && !installPid.isEmpty()) {
            intent.removeExtra("install_pid"); intent.removeExtra("install_rel");
            ui.post(new Runnable() { @Override public void run() { installApk(installPid, installRel); } });
        } else if (intent.getStringExtra("prefill_topic") != null) {
            final String t = intent.getStringExtra("prefill_topic");
            intent.removeExtra("prefill_topic");
            ui.post(new Runnable() { @Override public void run() {
                selectTab(TAB_COUNCIL);
                if (screens[TAB_COUNCIL] instanceof CouncilScreen) ((CouncilScreen) screens[TAB_COUNCIL]).setTopic(t);
            } });
        } else if (openPid != null && !openPid.isEmpty()) {
            intent.removeExtra("open_pid");
            ui.post(new Runnable() { @Override public void run() { openFilesTab(openPid); } });
        }
    }

    public void switchTab(int idx) { selectTab(idx); }

    public Screen screen(int idx) { return screens[idx]; }

    public void hideKeyboard() {
        android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        View v = getCurrentFocus();
        if (imm != null && v != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
    }

    public void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) { toast("无法打开链接"); }
    }

    public void selectTab(int idx) {
        if (currentTab == idx) return;
        int prevTab = currentTab;
        currentTab = idx;
        for (int i = 0; i < tabBoxes.length; i++) {
            boolean on = i == idx;
            tabIcons[i].setColor(on ? Ui.ACCENT : Ui.MUTED);
            tabLabels[i].setTextColor(on ? Ui.TEXT : Ui.MUTED);
            tabLabels[i].setTypeface(on ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
            tabBoxes[i].setBackground(on ? Ui.ripple(Ui.alpha(Ui.ACCENT, Ui.DARK ? 14 : 24), 10, Ui.alpha(Ui.ACCENT, 40)) : Ui.ripple(0x00000000, 10, Ui.alpha(Ui.ACCENT, 30)));
            tabTicks[i].setBackground(on ? Ui.round(Ui.ACCENT, 2) : null);
        }
        frame.removeAllViews();
        View v = screens[idx].view();
        if (v.getParent() instanceof ViewGroup) ((ViewGroup) v.getParent()).removeView(v);
        frame.addView(v);
        screens[idx].onShow();

        // 页面方向性滑入 + 淡入
        float dir = prevTab < 0 ? 0f : (idx > prevTab ? 1f : -1f);
        v.animate().cancel();
        v.setAlpha(0.35f);
        v.setTranslationX(dir * Ui.dp(32));
        v.animate().alpha(1f).translationX(0f).setDuration(250)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();

        final View activeIcon = tabIcons[idx];
        activeIcon.setScaleX(0.65f); activeIcon.setScaleY(0.65f);
        activeIcon.animate().scaleX(1f).scaleY(1f).setDuration(380).setInterpolator(new android.view.animation.OvershootInterpolator(3.5f)).start();
        tabLabels[idx].setAlpha(0.3f);
        tabLabels[idx].setTranslationY(Ui.dp(4));
        tabLabels[idx].animate().alpha(1f).translationY(0f).setDuration(280).setInterpolator(new android.view.animation.OvershootInterpolator(1.8f)).start();
        for (int i = 0; i < tabIcons.length; i++) {
            if (i != idx) {
                tabIcons[i].animate().cancel();
                tabIcons[i].setScaleX(1f); tabIcons[i].setScaleY(1f);
                tabLabels[i].animate().cancel();
                tabLabels[i].setAlpha(1f); tabLabels[i].setTranslationY(0f);
            }
        }
    }

    private void applyWindowBars() {
        Window w = getWindow();
        w.setStatusBarColor(Ui.BG);
        w.setNavigationBarColor(Ui.NAV_BG);
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE;
        if (!Ui.DARK) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        w.getDecorView().setSystemUiVisibility(flags);
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        Ui.applyTheme(this);
        applyWindowBars();
    }

    public void openFilesTab(String projectId) {
        selectTab(TAB_FILES);
        if (screens[TAB_FILES] instanceof FilesScreen) ((FilesScreen) screens[TAB_FILES]).openProject(projectId);
    }

    public void toast(String msg) {
        android.widget.Toast.makeText(this, msg, android.widget.Toast.LENGTH_SHORT).show();
    }

    public void shareText(String text, String subject) {
        try {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_SUBJECT, subject);
            send.putExtra(Intent.EXTRA_TEXT, text);
            startActivity(Intent.createChooser(send, "分享内容"));
        } catch (Exception e) { toast("没有可分享的应用"); }
    }

    public void shareUri(Uri uri, String mime, String label) {
        try {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType(mime);
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(send, "分享 / 导出 " + label));
        } catch (Exception e) { toast("没有可处理该文件的应用"); }
    }

    private File projectFile(String projectId, String rel) {
        try {
            File dir = store.projectDir(projectId);
            File f = new File(dir, rel).getCanonicalFile();
            if (!f.getPath().startsWith(dir.getCanonicalPath())) return null;
            return f;
        } catch (Exception e) { return null; }
    }

    public void openPath(String projectId, String rel, String mime) {
        File f = projectFile(projectId, rel);
        if (f == null || !f.exists()) { toast("文件不存在或已被清理"); return; }
        Uri uri = FileShareProvider.uriFor(this, "projects", projectId + "/" + rel);
        Intent view = new Intent(Intent.ACTION_VIEW);
        view.setDataAndType(uri, mime);
        view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(view);
        } catch (ActivityNotFoundException e) {
            shareUri(uri, mime, f.getName());
        } catch (Exception e) {
            toast("打开失败：" + e.getMessage());
        }
    }

    /** 安装本机编译生成的原生 APK（适配 Android 8+ 未知来源安装权限与 content:// 授权）。 */
    public void installApk(String projectId, String rel) {
        File f = projectFile(projectId, rel);
        if (f == null || !f.exists()) { toast("APK 文件不存在：" + rel); return; }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PackageManager pm = getPackageManager();
            if (!pm.canRequestPackageInstalls()) {
                new AlertDialog.Builder(this)
                        .setTitle("允许安装原生应用")
                        .setMessage("Android 8.0 及以上要求先授权「安装未知应用」：在下一页打开「允许来自此来源的应用」，再返回本页点击安装即可。")
                        .setPositiveButton("去授权", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface dialog, int which) {
                                try {
                                    Intent it = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                            Uri.parse("package:" + getPackageName()));
                                    startActivity(it);
                                } catch (Exception e) { toast("无法打开设置页，请在系统设置中手动允许安装未知应用"); }
                            }
                        })
                        .setNegativeButton("取消", null)
                        .show();
                return;
            }
        }
        openPath(projectId, rel, "application/vnd.android.package-archive");
    }

    public void onBackPressedCompat() {
        if (currentTab != TAB_COUNCIL) { selectTab(TAB_COUNCIL); return; }
        if (engine != null && engine.isRunning()) {
            new AlertDialog.Builder(this)
                    .setTitle("AI 议会正在讨论中")
                    .setMessage("返回桌面后议会将照常讨论并在完成后自动生成文件 / 原生 APK，你可以随时回来查看。")
                    .setPositiveButton("后台继续运行", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int which) { moveTaskToBack(true); }
                    })
                    .setNeutralButton("停止本次议事", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int which) { engine.abort(); }
                    })
                    .setNegativeButton("取消", null)
                    .show();
        } else {
            moveTaskToBack(true);
        }
    }

    @Override
    public void onBackPressed() {
        if (screens[currentTab] != null && screens[currentTab].onBack()) return;
        onBackPressedCompat();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        for (Screen s : screens) if (s != null) s.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("tab", currentTab);
    }

    @Override
    protected void onDestroy() {
        // 保留静态 engine 与后台任务（旋转/深色模式切换不中断议事与 APK 编译）
        super.onDestroy();
    }
}
