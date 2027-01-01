package com.aicouncil.hall;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 文件页：项目列表 → 项目详情（文件清单、预览、导出、ZIP 分享、删除）。 */
public class FilesScreen extends Screen {

    private ScrollView scroll;
    private LinearLayout box;
    private TextView headerTitle, headerSub, backBtn;
    private String openId = null;
    private String pendingExportId = null;

    public FilesScreen(MainActivity a) {
        super(a);

        LinearLayout header = Ui.hbox(a);
        header.setPadding(Ui.dp(12), Ui.dp(12), Ui.dp(16), Ui.dp(6));

        backBtn = Ui.tv(a, "‹", 28, Ui.ACCENT, false);
        backBtn.setGravity(Gravity.CENTER);
        backBtn.setPadding(Ui.dp(4), 0, Ui.dp(10), Ui.dp(4));
        backBtn.setVisibility(View.GONE);
        backBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                openId = null;
                render();
            }
        });
        header.addView(backBtn);

        LinearLayout col = Ui.vbox(a);
        col.setLayoutParams(Ui.lpw1());
        headerTitle = Ui.tv(a, "产出文件", 21, Ui.TEXT, true);
        headerSub = Ui.tv(a, "", 11, Ui.MUTED, false);
        col.addView(headerTitle);
        col.addView(headerSub);
        header.addView(col);

        TextView refresh = Ui.button(a, "刷新", Ui.rippleStroke(Ui.CARD2, 10, Ui.LINE, Ui.alpha(Ui.ACCENT, 45)), Ui.ACCENT, 11);
        refresh.setPadding(Ui.dp(10), Ui.dp(5), Ui.dp(10), Ui.dp(5));
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { render(); }
        });
        header.addView(refresh);
        root.addView(header);

        scroll = new ScrollView(a);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        box = Ui.vbox(a);
        box.setPadding(Ui.dp(14), Ui.dp(4), Ui.dp(14), Ui.dp(28));
        scroll.addView(box, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
    }

    @Override
    public void onShow() {
        render();
    }

    @Override
    public boolean onBack() {
        if (openId != null) {
            openId = null;
            render();
            return true;
        }
        return false;
    }

    public void openProject(String projectId) {
        openId = projectId;
        render();
        scroll.post(new Runnable() {
            @Override public void run() { scroll.fullScroll(View.FOCUS_UP); }
        });
    }

    private void render() {
        box.removeAllViews();
        if (openId != null) {
            renderDetail(openId);
        } else {
            renderList();
        }
        Ui.staggerIn(box);
    }

    // ----------------------- 项目列表 -----------------------

    private void renderList() {
        headerTitle.setText("产出文件");
        headerSub.setText("议事生成的全部文件都在这里：可预览、导出到手机或打包分享");
        backBtn.setVisibility(View.GONE);

        List<JSONObject> projects = act.store.listProjects();
        if (projects.isEmpty()) {
            LinearLayout card = Ui.card(act);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, Ui.dp(14), 0, 0);
            card.setLayoutParams(lp);
            TextView t1 = Ui.tv(act, "还没有议事成果", 16, Ui.TEXT, true);
            TextView t2 = Ui.tv(act, "去「议事」页召集一场圆桌会议，AI 们讨论、分工后产出的文件会自动出现在这里。", 13, Ui.SUB, false);
            t2.setPadding(0, Ui.dp(6), 0, 0);
            TextView go = Ui.primaryBtn(act, "去发起议事");
            go.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { act.switchTab(MainActivity.TAB_COUNCIL); }
            });
            LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            glp.setMargins(0, Ui.dp(12), 0, 0);
            card.addView(t1);
            card.addView(t2);
            card.addView(go, glp);
            box.addView(card);
            return;
        }
        for (int i = 0; i < projects.size(); i++) {
            box.addView(projectCard(projects.get(i)));
        }
    }

    private View projectCard(final JSONObject p) {
        final String id = p.optString("id");
        String title = p.optString("title", "未命名议事");
        String topic = p.optString("topic", "");
        long created = p.optLong("createdAt");
        int count = p.optInt("fileCount");
        long size = p.optLong("size");

        LinearLayout card = Ui.card(act);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(12), 0, 0);
        card.setLayoutParams(lp);

        LinearLayout top = Ui.hbox(act);
        TextView t = Ui.tv(act, title, 16, Ui.TEXT, true);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setLayoutParams(Ui.lpw1());
        TextView d = Ui.tv(act, FileStore.fmtTime(created), 11, Ui.MUTED, false);
        d.setPadding(Ui.dp(8), 0, 0, 0);
        top.addView(t);
        top.addView(d);
        card.addView(top);

        String oneLineTopic = topic.replaceAll("\\s+", " ").trim();
        if (!oneLineTopic.isEmpty() && !oneLineTopic.equals(title)) {
            TextView tp = Ui.tv(act, oneLineTopic, 12, Ui.SUB, false);
            tp.setMaxLines(2);
            tp.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tp.setPadding(0, Ui.dp(6), 0, 0);
            card.addView(tp);
        }
        TextView meta = Ui.tv(act, count + " 个文件 · " + FileStore.humanSize(size), 11, Ui.MUTED, false);
        meta.setPadding(0, Ui.dp(6), 0, 0);
        card.addView(meta);

        LinearLayout row = Ui.hbox(act);
        TextView b1 = Ui.primaryBtn(act, "查看");
        b1.setPadding(Ui.dp(8), Ui.dp(8), Ui.dp(8), Ui.dp(8));
        b1.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openProject(id); }
        });
        TextView b2 = Ui.ghostBtn(act, "导出到手机");
        b2.setPadding(Ui.dp(8), Ui.dp(8), Ui.dp(8), Ui.dp(8));
        b2.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startExport(id); }
        });
        TextView b3 = Ui.ghostBtn(act, "ZIP 分享");
        b3.setPadding(Ui.dp(8), Ui.dp(8), Ui.dp(8), Ui.dp(8));
        b3.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { shareZip(id); }
        });
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.25f);
        p2.setMargins(Ui.dp(8), 0, 0, 0);
        LinearLayout.LayoutParams p3 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f);
        p3.setMargins(Ui.dp(8), 0, 0, 0);
        row.addView(b1, p1);
        row.addView(b2, p2);
        row.addView(b3, p3);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.setMargins(0, Ui.dp(12), 0, 0);
        card.addView(row, rlp);

        TextView del = Ui.tv(act, "删除本项目", 11, Ui.RED, false);
        del.setPadding(0, Ui.dp(10), 0, 0);
        del.setGravity(Gravity.END);
        del.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                new AlertDialog.Builder(act)
                        .setTitle("删除项目")
                        .setMessage("确定删除整个项目及其中所有文件？此操作不可恢复。")
                        .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface dia, int which) {
                                act.store.deleteProject(id);
                                act.toast("已删除项目");
                                render();
                            }
                        })
                        .setNegativeButton("取消", null)
                        .show();
            }
        });
        card.addView(del);
        return card;
    }

    // ----------------------- 项目详情 -----------------------

    private void renderDetail(final String id) {
        JSONObject meta = act.store.meta(id);
        List<JSONObject> files = act.store.listFiles(id);
        long total = 0;
        for (JSONObject f : files) total += f.optLong("size");

        headerTitle.setText(meta.optString("title", "项目"));
        headerSub.setText(FileStore.fmtTime(meta.optLong("createdAt")) + " · " + files.size() + " 个文件 · " + FileStore.humanSize(total));
        backBtn.setVisibility(View.VISIBLE);

        String topic = meta.optString("topic", "").trim();
        if (!topic.isEmpty()) {
            LinearLayout tc = Ui.card(act);
            tc.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            tlp.setMargins(0, Ui.dp(8), 0, 0);
            tc.setLayoutParams(tlp);
            tc.addView(Ui.tv(act, "议题", 11, Ui.MUTED, false));
            TextView tv = Ui.tv(act, topic, 13, Ui.TEXT, false);
            tv.setPadding(0, Ui.dp(3), 0, 0);
            tc.addView(tv);
            box.addView(tc);
        }

        List<String> apkPaths = new ArrayList<String>();
        for (JSONObject f : files) {
            String rp = f.optString("path");
            if ("apk".equalsIgnoreCase(FileStore.extOf(rp))) apkPaths.add(rp);
        }
        if (!apkPaths.isEmpty()) {
            final String targetApk = apkPaths.get(0);
            LinearLayout apkBanner = Ui.card(act);
            apkBanner.setBackground(Ui.round(Ui.CARD, 18, Ui.alpha(Ui.GREEN, 150), 1));
            apkBanner.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            bl.setMargins(0, Ui.dp(8), 0, 0);
            apkBanner.setLayoutParams(bl);
            apkBanner.addView(Ui.tv(act, "已生成原生 APK（本机编译 + 签名）", 13, Ui.GREEN, true));
            apkBanner.addView(Ui.tv(act, targetApk, 11, Ui.MUTED, false));
            TextView inst = Ui.primaryBtn(act, "安装 APK 到手机");
            inst.setPadding(Ui.dp(8), Ui.dp(9), Ui.dp(8), Ui.dp(9));
            inst.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { act.installApk(id, targetApk); }
            });
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            il.setMargins(0, Ui.dp(8), 0, 0);
            apkBanner.addView(inst, il);
            box.addView(apkBanner);
        }

        // 操作按钮
        LinearLayout actions = Ui.hbox(act);
        TextView export = Ui.ghostBtn(act, "导出到手机");
        export.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startExport(id); }
        });
        TextView zip = Ui.ghostBtn(act, "分享 ZIP");
        zip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { shareZip(id); }
        });
        TextView refresh = Ui.ghostBtn(act, "刷新");
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { render(); }
        });
        LinearLayout.LayoutParams a1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        LinearLayout.LayoutParams a2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        a2.setMargins(Ui.dp(8), 0, 0, 0);
        LinearLayout.LayoutParams a3 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f);
        a3.setMargins(Ui.dp(8), 0, 0, 0);
        actions.addView(export, a1);
        actions.addView(zip, a2);
        actions.addView(refresh, a3);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        alp.setMargins(0, Ui.dp(10), 0, 0);
        box.addView(actions, alp);

        // 文件清单
        LinearLayout listCard = Ui.card(act);
        listCard.setPadding(Ui.dp(10), Ui.dp(6), Ui.dp(10), Ui.dp(8));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.setMargins(0, Ui.dp(12), 0, 0);
        listCard.setLayoutParams(clp);

        if (files.isEmpty()) {
            TextView empty = Ui.tv(act, "这个项目里还没有文件。可能是议事被中断或文件未写入，可以回到「议事」页重试。", 13, Ui.SUB, false);
            empty.setPadding(Ui.dp(4), Ui.dp(10), Ui.dp(4), Ui.dp(10));
            listCard.addView(empty);
        } else {
            for (int i = 0; i < files.size(); i++) {
                final JSONObject f = files.get(i);
                final String path = f.optString("path");
                listCard.addView(fileRow(id, path, f.optLong("size")));
                if (i < files.size() - 1) listCard.addView(Ui.divider(act));
            }
        }
        box.addView(listCard);
        box.addView(Ui.spacer(act, 8));
        TextView tip = Ui.tv(act, "点文件即可预览；导出会通过系统文件选择器把整个项目保存为一个文件夹（例如存到「下载」）。", 11, Ui.MUTED, false);
        tip.setPadding(Ui.dp(4), Ui.dp(4), Ui.dp(4), 0);
        box.addView(tip);
    }

    private View fileRow(final String projectId, final String path, long size) {
        LinearLayout row = Ui.hbox(act);
        row.setPadding(Ui.dp(2), Ui.dp(10), Ui.dp(2), Ui.dp(10));
        row.setBackground(Ui.ripple(0x00000000, 8, 0x22FFFFFF));
        row.setClickable(true);

        String ext = FileStore.extOf(path);
        String label = ext.isEmpty() ? "FILE" : ext.toUpperCase(Locale.ROOT);
        if (label.length() > 4) label = label.substring(0, 4);
        TextView badge = new TextView(act);
        badge.setText(label);
        badge.setTextSize(9.5f);
        badge.setTextColor(0xFFFFFFFF);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(Ui.round(badgeColor(ext), 6));
        badge.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(40), Ui.dp(28)));
        row.addView(badge);

        LinearLayout col = Ui.vbox(act);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        col.setPadding(Ui.dp(10), 0, Ui.dp(6), 0);
        String name = path;
        String dir = "";
        int slash = path.lastIndexOf('/');
        if (slash >= 0) { dir = path.substring(0, slash); name = path.substring(slash + 1); }
        TextView nameTv = Ui.tv(act, name, 13, Ui.TEXT, false);
        nameTv.setSingleLine(true);
        nameTv.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        col.addView(nameTv);
        if (!dir.isEmpty()) {
            TextView dirTv = Ui.tv(act, dir + "/", 11, Ui.MUTED, false);
            dirTv.setSingleLine(true);
            dirTv.setEllipsize(android.text.TextUtils.TruncateAt.START);
            col.addView(dirTv);
        }
        row.addView(col);

        TextView sizeTv = Ui.tv(act, FileStore.humanSize(size), 11, Ui.MUTED, false);
        sizeTv.setPadding(Ui.dp(6), 0, Ui.dp(2), 0);
        row.addView(sizeTv);

        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                PreviewDialog.show(act, projectId, path, new PreviewDialog.Listener() {
                    @Override public void onDeleted() { render(); }
                });
            }
        });
        return row;
    }

    private int badgeColor(String ext) {
        switch (ext) {
            case "md": case "markdown": case "txt": case "doc": case "docx": return 0xFF3B82F6;
            case "html": case "htm": case "css": case "js": case "ts": case "py": case "java": case "kt":
            case "json": case "sh": case "sql": case "yml": case "yaml": case "xml": return 0xFF8B5CF6;
            case "csv": case "xls": case "xlsx": return 0xFF10B981;
            case "svg": case "png": case "jpg": case "jpeg": case "webp": return 0xFFF59E0B;
            default: return 0xFF64748B;
        }
    }

    // ----------------------- 导出 / 分享 -----------------------

    public void startExport(String projectId) {
        pendingExportId = projectId;
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            act.startActivityForResult(i, MainActivity.REQ_EXPORT);
        } catch (Exception e) {
            pendingExportId = null;
            act.toast("无法打开系统文件选择器");
        }
    }

    public void shareZip(final String projectId) {
        act.toast("正在打包 ZIP…");
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final File zip = act.store.zipProject(projectId);
                    act.ui.post(new Runnable() {
                        @Override public void run() {
                            act.shareUri(FileShareProvider.uriFor(act, "exports", zip.getName()), "application/zip", zip.getName());
                        }
                    });
                } catch (final Exception e) {
                    act.ui.post(new Runnable() {
                        @Override public void run() { act.toast("打包失败：" + e.getMessage()); }
                    });
                }
            }
        }, "zip-export").start();
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != MainActivity.REQ_EXPORT) return;
        final String id = pendingExportId;
        pendingExportId = null;
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null || id == null) {
            act.toast("已取消导出");
            return;
        }
        final Uri tree = data.getData();
        act.toast("正在导出…");
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    String title = act.store.meta(id).optString("title", "AI议事厅成果");
                    final int n = SafExport.export(act, tree, act.store.projectDir(id), title);
                    act.ui.post(new Runnable() {
                        @Override public void run() { act.toast("已导出 " + n + " 个文件到「" + title + "」文件夹"); }
                    });
                } catch (final Exception e) {
                    act.ui.post(new Runnable() {
                        @Override public void run() { act.toast("导出失败：" + e.getMessage()); }
                    });
                }
            }
        }, "saf-export").start();
    }
}
