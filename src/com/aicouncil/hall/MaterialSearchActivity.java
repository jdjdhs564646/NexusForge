package com.aicouncil.hall;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 联网素材库：实时检索网页资料、GitHub 开源参考与开源矢量图标素材。 */
public class MaterialSearchActivity extends Activity {

    private EditText qEt;
    private TextView statusTv, autoTv, saveBtn, sendBtn;
    private LinearLayout resultsBox;
    private ScrollView sv;
    private WebMaterialHub.Bundle lastBundle;
    private boolean fromMeeting = false;
    private boolean searching = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.applyTheme(this);
        Window w = getWindow();
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        w.setStatusBarColor(Ui.BG);
        w.setNavigationBarColor(Ui.NAV_BG);

        fromMeeting = getIntent().getBooleanExtra("from_meeting", false);
        String initQ = getIntent().getStringExtra("q");

        LinearLayout root = Ui.vbox(this);
        root.setBackgroundColor(Ui.BG);

        // 顶栏
        LinearLayout top = Ui.hbox(this);
        top.setBackgroundColor(Ui.CARD);
        top.setPadding(Ui.dp(8), Ui.dp(10), Ui.dp(12), Ui.dp(10));
        TextView back = Ui.tv(this, "‹", 30, Ui.TEXT, false);
        back.setGravity(Gravity.CENTER);
        back.setPadding(Ui.dp(8), 0, Ui.dp(8), 0);
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        top.addView(back);

        LinearLayout tc = Ui.vbox(this);
        tc.setLayoutParams(Ui.lpw1());
        tc.addView(Ui.tv(this, "联网素材库", 18, Ui.TEXT, true));
        tc.addView(Ui.tv(this, "网页资料 · GitHub 开源 · 免费矢量图标", 11, Ui.MUTED, false));
        top.addView(tc);

        autoTv = Ui.pillBtn(this, autoLabel(), WebMaterialHub.isAutoSearch(this) ? Ui.GREEN : Ui.MUTED);
        autoTv.setTextSize(11.5f);
        autoTv.setPadding(Ui.dp(9), Ui.dp(6), Ui.dp(9), Ui.dp(6));
        autoTv.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean now = !WebMaterialHub.isAutoSearch(MaterialSearchActivity.this);
                WebMaterialHub.setAutoSearch(MaterialSearchActivity.this, now);
                autoTv.setText(autoLabel());
                toast(now ? "已开启：AI 开会/群聊时自动联网查资料" : "已关闭自动联网");
            }
        });
        top.addView(autoTv);
        root.addView(top);

        // 搜索输入栏
        LinearLayout sBar = Ui.hbox(this);
        sBar.setPadding(Ui.dp(12), Ui.dp(12), Ui.dp(12), Ui.dp(4));
        qEt = Ui.field(this, "搜配色方案、实现思路、图标素材…", 14);
        qEt.setSingleLine(true);
        qEt.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        LinearLayout.LayoutParams qlp = Ui.lpw1();
        qlp.setMargins(0, 0, Ui.dp(8), 0);
        sBar.addView(qEt, qlp);
        TextView go = Ui.gradBtn(this, "搜索");
        go.setTextSize(14);
        go.setPadding(Ui.dp(18), Ui.dp(10), Ui.dp(18), Ui.dp(10));
        go.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { startSearch(qEt.getText().toString()); } });
        sBar.addView(go);
        root.addView(sBar);

        // 快捷搜索词
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout qRow = Ui.hbox(this);
        qRow.setPadding(Ui.dp(12), Ui.dp(6), Ui.dp(12), Ui.dp(6));
        String[] hints = {"闹钟 图标", "赛博朋克 UI 配色", "天气 App 图标", "极简记账 开源", "Material You 配色规范", "游戏手柄 icon"};
        String[] labels = {"⏰ 闹钟图标", "🌆 赛博朋克配色", "🌤 天气图标", "💰 记账开源参考", "🎨 Material 配色规范", "🎮 游戏图标"};
        for (int i = 0; i < labels.length; i++) {
            final String query = hints[i];
            TextView chip = Ui.tv(this, labels[i], 12, Ui.ACCENT, false);
            chip.setPadding(Ui.dp(10), Ui.dp(6), Ui.dp(10), Ui.dp(6));
            chip.setBackground(Ui.rippleStroke(Ui.CARD, 13, Ui.LINE, Ui.alpha(Ui.ACCENT, 50)));
            Ui.bouncy(chip, 0.92f);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { qEt.setText(query); qEt.setSelection(qEt.getText().length()); startSearch(query); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, Ui.dp(7), 0);
            qRow.addView(chip, lp);
        }
        hs.addView(qRow);
        root.addView(hs);

        statusTv = Ui.tv(this, "", 12, Ui.SUB, false);
        statusTv.setPadding(Ui.dp(14), Ui.dp(4), Ui.dp(14), Ui.dp(4));
        statusTv.setVisibility(View.GONE);
        root.addView(statusTv);

        sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        resultsBox = Ui.vbox(this);
        resultsBox.setPadding(Ui.dp(12), Ui.dp(4), Ui.dp(12), Ui.dp(16));
        sv.addView(resultsBox);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 底部操作栏
        LinearLayout bottom = Ui.hbox(this);
        bottom.setBackgroundColor(Ui.CARD);
        bottom.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
        saveBtn = Ui.ghostBtn(this, "📦 存入文件工坊");
        saveBtn.setTextSize(13f);
        saveBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        saveBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { savePack(); } });
        bottom.addView(saveBtn);

        sendBtn = Ui.gradBtn(this, fromMeeting ? "🚀 发给群里的 AI" : "🚀 带去开会讨论");
        sendBtn.setTextSize(13.5f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        slp.setMargins(Ui.dp(10), 0, 0, 0);
        bottom.addView(sendBtn, slp);
        sendBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { sendToAi(); } });

        root.addView(bottom);
        setContentView(root);

        showEmptyState();
        if (initQ != null && !initQ.trim().isEmpty()) {
            qEt.setText(initQ);
            qEt.setSelection(qEt.getText().length());
            startSearch(initQ);
        }
    }

    private String autoLabel() {
        return WebMaterialHub.isAutoSearch(this) ? "自动联网:开" : "自动联网:关";
    }

    private void showEmptyState() {
        resultsBox.removeAllViews();
        LinearLayout card = Ui.card(this);
        card.setPadding(Ui.dp(18), Ui.dp(18), Ui.dp(18), Ui.dp(18));
        LinearLayout head = Ui.hbox(this);
        IconView iv = new IconView(this).setIconPath(Icons.get("materials")).setColor(Ui.ACCENT);
        LinearLayout.LayoutParams ivlp = new LinearLayout.LayoutParams(Ui.dp(30), Ui.dp(30));
        ivlp.setMargins(0, 0, Ui.dp(10), 0);
        head.addView(iv, ivlp);
        head.addView(Ui.tv(this, "让 AI 告别闭门造车", 17, Ui.TEXT, true));
        card.addView(head);
        TextView p = Ui.tv(this,
                "输入关键词（或点上方标签），实时联网查找：\n\n" +
                        "🌐 真实网页资料：配色方案、设计规范、功能实现思路\n" +
                        "🐙 GitHub 开源项目：同类开源 App 的设计与参考\n" +
                        "🎨 矢量图标素材：搜到后直接画出预览，保存即生成纯 Java 路径绘制代码（不用 R.drawable，子 APK 能直接编译通过）\n\n" +
                        "顶栏「自动联网」开着时，AI 在议事和会议群里讨论前也会自动去联网搜资料参考。",
                13, Ui.SUB, false);
        p.setLineSpacing(Ui.dp(5), 1f);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.setMargins(0, Ui.dp(12), 0, 0);
        card.addView(p, plp);
        resultsBox.addView(card);
        Ui.popIn(card, 0);
    }

    private void startSearch(String raw) {
        final String q = raw == null ? "" : raw.trim();
        if (q.isEmpty()) { toast("先输入要找的素材关键词"); return; }
        if (searching) { toast("正在搜索中，稍等一下～"); return; }
        searching = true;
        lastBundle = null;
        statusTv.setVisibility(View.VISIBLE);
        resultsBox.removeAllViews();
        saveBtn.setEnabled(false); sendBtn.setEnabled(false); saveBtn.setAlpha(0.5f); sendBtn.setAlpha(0.5f);

        WebMaterialHub.searchAsync(q, new WebMaterialHub.Callback() {
            @Override public void onProgress(String stepText) { statusTv.setText("⏳ " + stepText); }

            @Override public void onDone(WebMaterialHub.Bundle bundle) {
                searching = false;
                lastBundle = bundle;
                saveBtn.setEnabled(true); sendBtn.setEnabled(true); saveBtn.setAlpha(1f); sendBtn.setAlpha(1f);
                renderBundle(bundle);
            }
        });
    }

    private void renderBundle(WebMaterialHub.Bundle b) {
        resultsBox.removeAllViews();
        statusTv.setVisibility(View.VISIBLE);
        int found = b.webs.size() + b.repos.size() + b.icons.size();
        statusTv.setText(found == 0 ? "这次没搜到结果，换个简短的关键词试试（中文图标词可以改成英文试试）" : ("✓ 联网搜索完成：共找到 " + found + " 条可用素材"));

        if (!b.webs.isEmpty()) {
            resultsBox.addView(sectionTitle("🌐 网页资料参考", b.webs.size()));
            for (final WebItemLike w : wrapWebs(b.webs)) {
                LinearLayout card = Ui.card(this);
                card.setPadding(Ui.dp(13), Ui.dp(11), Ui.dp(13), Ui.dp(11));
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clp.setMargins(0, 0, 0, Ui.dp(8));
                card.setLayoutParams(clp);
                card.addView(Ui.tv(this, w.title, 14, Ui.TEXT, true));
                if (w.snippet != null && !w.snippet.isEmpty()) {
                    TextView sn = Ui.tv(this, w.snippet, 12, Ui.SUB, false);
                    sn.setLineSpacing(Ui.dp(3), 1f);
                    card.addView(sn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                }
                if (!w.url.isEmpty()) {
                    TextView u = Ui.tv(this, "🔗 点击查看原文 ›", 11, Ui.ACCENT, false);
                    u.setPadding(0, Ui.dp(5), 0, 0);
                    card.addView(u);
                    card.setClickable(true);
                    Ui.bouncy(card, 0.98f);
                    card.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) { openLink(w.url); }
                    });
                }
                resultsBox.addView(card);
            }
        }

        if (!b.repos.isEmpty()) {
            resultsBox.addView(sectionTitle("🐙 GitHub 开源参考", b.repos.size()));
            for (final String[] r : b.repos) {
                LinearLayout card = Ui.card(this);
                card.setPadding(Ui.dp(13), Ui.dp(10), Ui.dp(13), Ui.dp(10));
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clp.setMargins(0, 0, 0, Ui.dp(8));
                card.setLayoutParams(clp);
                LinearLayout hr = Ui.hbox(this);
                TextView name = Ui.tv(this, r[0], 13.5f, Ui.ACCENT, true);
                name.setLayoutParams(Ui.lpw1());
                name.setSingleLine(true); name.setEllipsize(TextUtils.TruncateAt.MIDDLE);
                hr.addView(name);
                hr.addView(Ui.tv(this, "★ " + r[2], 11.5f, Ui.AMBER, true));
                card.addView(hr);
                TextView d = Ui.tv(this, r[1] == null || r[1].isEmpty() ? "（暂无简介）" : r[1], 12, Ui.SUB, false);
                d.setPadding(0, Ui.dp(4), 0, 0);
                card.addView(d);
                card.setClickable(true);
                Ui.bouncy(card, 0.98f);
                card.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { openLink(r[3]); }
                });
                resultsBox.addView(card);
            }
        }

        if (!b.icons.isEmpty()) {
            resultsBox.addView(sectionTitle("🎨 矢量图标素材（已转纯代码路径）", b.icons.size()));
            LinearLayout gridCard = Ui.card(this);
            gridCard.setPadding(Ui.dp(10), Ui.dp(10), Ui.dp(10), Ui.dp(8));
            LinearLayout row = null;
            for (int i = 0; i < b.icons.size(); i++) {
                if (i % 4 == 0) {
                    row = Ui.hbox(this);
                    row.setGravity(Gravity.CENTER);
                    gridCard.addView(row);
                }
                final WebMaterialHub.IconItem ic = b.icons.get(i);
                LinearLayout cell = Ui.vbox(this);
                cell.setGravity(Gravity.CENTER);
                cell.setBackground(Ui.round(Ui.CARD2, 13));
                cell.setPadding(Ui.dp(4), Ui.dp(9), Ui.dp(4), Ui.dp(7));
                IconView iv = new IconView(this).setIconPath(ic.pathData).setColor(Ui.ACCENT);
                cell.addView(iv, new LinearLayout.LayoutParams(Ui.dp(32), Ui.dp(32)));
                String nm = ic.shortName.length() > 9 ? ic.shortName.substring(0, 9) : ic.shortName;
                TextView nt = Ui.tv(this, nm, 10, Ui.MUTED, false);
                nt.setSingleLine(true);
                cell.addView(nt);
                Ui.bouncy(cell, 0.88f);
                cell.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { Ui.popBounce(v); toast("图标「" + ic.shortName + "」会随素材包一起保存为 Java 绘制类"); }
                });
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                clp.setMargins(Ui.dp(4), 0, Ui.dp(4), Ui.dp(6));
                row.addView(cell, clp);
            }
            resultsBox.addView(gridCard);
        }

        Ui.staggerIn(resultsBox);
    }

    private static class WebItemLike { String title, snippet, url; }
    private java.util.List<WebItemLike> wrapWebs(java.util.List<WebMaterialHub.WebItem> in) {
        java.util.List<WebItemLike> out = new java.util.ArrayList<WebItemLike>();
        for (WebMaterialHub.WebItem w : in) { WebItemLike l = new WebItemLike(); l.title = w.title; l.snippet = w.snippet; l.url = w.url; out.add(l); }
        return out;
    }

    private TextView sectionTitle(String t, int n) {
        TextView tv = Ui.tv(this, t + "（" + n + "）", 14, Ui.TEXT, true);
        tv.setPadding(Ui.dp(2), Ui.dp(10), 0, Ui.dp(8));
        return tv;
    }

    private void openLink(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception e) { toast("打不开链接"); }
    }

    private void savePack() {
        if (lastBundle == null) { toast("先搜索一份素材再保存"); return; }
        try {
            FileStore store = new FileStore(getApplicationContext());
            final String pid = WebMaterialHub.saveToProject(store, lastBundle);
            FxViews.ConfettiView cv = new FxViews.ConfettiView(this);
            ((ViewGroup) getWindow().getDecorView()).addView(cv, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            new android.app.AlertDialog.Builder(this)
                    .setTitle("素材包已保存到文件工坊 🎉")
                    .setMessage("已生成「素材资料.md」" + (lastBundle.icons.isEmpty() ? "" : " 和纯 Java 图标绘制类 src/SvgIconAssets.java") + "，去文件工坊就能预览或直接用。")
                    .setPositiveButton("去看看", new android.content.DialogInterface.OnClickListener() {
                        @Override public void onClick(android.content.DialogInterface d, int w) {
                            Intent it = new Intent(MaterialSearchActivity.this, MainActivity.class);
                            it.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
                            it.putExtra("open_pid", pid);
                            startActivity(it);
                        }
                    })
                    .setNegativeButton("继续搜", null)
                    .show();
        } catch (Exception e) { toast("保存失败：" + e.getMessage()); }
    }

    private void sendToAi() {
        if (lastBundle == null) { toast("先搜索一份素材再发给 AI"); return; }
        MeetingEngine eng = MeetingActivity.getSharedEngine();
        if (fromMeeting && eng != null && !eng.groupMembers().isEmpty()) {
            String q = lastBundle.query;
            String dir = lastBundle.digestForPrompt();
            eng.userSend("🌐 我刚联网搜了「" + q + "」的真实资料和图标素材，你们参考着做！", null, dir, false, false);
            FxViews.ConfettiView cv = new FxViews.ConfettiView(this);
            ((ViewGroup) getWindow().getDecorView()).addView(cv, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            toast("已把素材包发给群里的 AI 模型！");
            finish();
            return;
        }
        Intent it = new Intent(this, MainActivity.class);
        it.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        it.putExtra("prefill_topic", lastBundle.query + "\n\n（提示：请结合联网搜到的资料与素材做）");
        startActivity(it);
        toast("已填入议事厅议题，点「开始议事」即可");
    }

    private void toast(String s) { android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show(); }
}
