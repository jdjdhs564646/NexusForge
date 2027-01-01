package com.aicouncil.hall;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import com.aicouncil.hall.plugin.Plugin;
import com.aicouncil.hall.plugin.PluginManager;

import org.json.JSONObject;

import java.io.File;
import java.io.InputStream;
import java.util.List;

/** 插件中心界面：列表、开关、自定义插件编辑、JSON 导入/导出/复制。 */
public class PluginUi {

    public static final int REQ_IMPORT_PLUGIN = 1002;
    private static Runnable sRefreshCb;

    private static final String[] COLORS = {"#10B981", "#F59E0B", "#6C8CFF", "#8B5CF6", "#F87171", "#22D3EE", "#F472B6"};

    public static void renderSection(final MainActivity act, LinearLayout parent, final Runnable refresh) {
        LinearLayout card = Ui.card(act);
        card.setBackground(Ui.round(Ui.CARD, 20, Ui.alpha(Ui.ACCENT2, 110), 1));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.setMargins(0, Ui.dp(12), 0, 0);
        card.setLayoutParams(clp);
        card.addView(Ui.tv(act, "插件中心", 16, Ui.TEXT, true));
        TextView sub = Ui.tv(act, "给 AI 议会挂载能力插件：内置「原生 APK 工厂」「PDF 报告」，也可以自己编写规则插件或导入分享插件 JSON。", 12, Ui.MUTED, false);
        sub.setPadding(0, Ui.dp(4), 0, 0);
        card.addView(sub);

        final PluginManager pm = new PluginManager(act);
        List<Plugin> all = pm.all();
        for (int i = 0; i < all.size(); i++) {
            final Plugin p = all.get(i);
            LinearLayout box = Ui.vbox(act);
            box.setPadding(0, Ui.dp(12), 0, 0);
            card.addView(box);

            LinearLayout top = Ui.hbox(act);
            TextView dot = Ui.tv(act, "▪", 20, Color.parseColor(p.color), true);
            dot.setPadding(0, 0, Ui.dp(6), 0);
            top.addView(dot);

            LinearLayout col = Ui.vbox(act);
            col.setLayoutParams(Ui.lpw1());
            col.addView(Ui.tv(act, p.name + (p.builtin ? "  [内置]" : "  [自定义]"), 14, Ui.TEXT, true));
            col.addView(Ui.tv(act, p.desc, 11, Ui.MUTED, false));
            top.addView(col);

            final Switch sw = new Switch(act);
            sw.setChecked(p.enabled);
            sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    new PluginManager(act).setEnabled(p.id, isChecked);
                }
            });
            top.addView(sw);
            box.addView(top);

            LinearLayout ops = Ui.hbox(act);
            if (p.builtin) {
                ops.addView(opBtn(act, "查看规则", new View.OnClickListener() {
                    @Override public void onClick(View v) { showBuiltinPrompt(act, p); }
                }), Ui.lpw1());
            } else {
                ops.addView(opBtn(act, "编辑", new View.OnClickListener() {
                    @Override public void onClick(View v) { openEditDialog(act, p, refresh); }
                }), Ui.lpw1());
            }
            LinearLayout.LayoutParams midLp = Ui.lpw1(); midLp.setMargins(Ui.dp(6), 0, 0, 0);
            ops.addView(opBtn(act, "导出 JSON", new View.OnClickListener() {
                @Override public void onClick(View v) { exportPlugin(act, p); }
            }), midLp);
            if (!p.builtin) {
                LinearLayout.LayoutParams delLp = Ui.lpw1(); delLp.setMargins(Ui.dp(6), 0, 0, 0);
                TextView del = opBtn(act, "删除", new View.OnClickListener() {
                    @Override public void onClick(View v) { new PluginManager(act).remove(p.id); refresh.run(); }
                });
                del.setTextColor(Ui.RED);
                ops.addView(del, delLp);
            }
            LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            olp.setMargins(0, Ui.dp(8), 0, 0);
            box.addView(ops, olp);
        }

        LinearLayout addRow = Ui.hbox(act);
        TextView newBtn = Ui.primaryBtn(act, "＋ 新建自定义插件");
        newBtn.setPadding(Ui.dp(8), Ui.dp(10), Ui.dp(8), Ui.dp(10));
        newBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openEditDialog(act, null, refresh); }
        });
        TextView impBtn = Ui.ghostBtn(act, "粘贴 / 导入插件");
        impBtn.setPadding(Ui.dp(8), Ui.dp(10), Ui.dp(8), Ui.dp(10));
        impBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openImportDialog(act, refresh); }
        });
        LinearLayout.LayoutParams a1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f);
        LinearLayout.LayoutParams a2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        a2.setMargins(Ui.dp(8), 0, 0, 0);
        addRow.addView(newBtn, a1); addRow.addView(impBtn, a2);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.setMargins(0, Ui.dp(14), 0, 0);
        card.addView(addRow, rlp);

        parent.addView(card);
    }

    private static TextView opBtn(MainActivity act, String label, View.OnClickListener l) {
        TextView b = Ui.ghostBtn(act, label);
        b.setTextSize(11f);
        b.setPadding(Ui.dp(6), Ui.dp(7), Ui.dp(6), Ui.dp(7));
        b.setOnClickListener(l);
        return b;
    }

    private static void showBuiltinPrompt(MainActivity act, Plugin p) {
        ScrollView sv = new ScrollView(act);
        TextView tv = Ui.tv(act, p.prompt, 12, Ui.TEXT, false);
        tv.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(14), Ui.dp(12));
        sv.addView(tv);
        new AlertDialog.Builder(act).setTitle(p.name + " · 注入给 AI 的规则").setView(sv).setPositiveButton("知道了", null).show();
    }

    public static void openEditDialog(final MainActivity act, final Plugin existing, final Runnable refresh) {
        final Dialog d = new Dialog(act);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = Ui.vbox(act);
        box.setBackground(Ui.round(Ui.CARD, 20));
        box.setPadding(Ui.dp(16), Ui.dp(14), Ui.dp(16), Ui.dp(14));

        TextView title = Ui.tv(act, existing == null ? "新建自定义插件" : "编辑自定义插件", 16, Ui.TEXT, true);
        box.addView(title);

        ScrollView sv = new ScrollView(act);
        LinearLayout form = Ui.vbox(act);
        sv.addView(form);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        slp.setMargins(0, Ui.dp(8), 0, Ui.dp(10));
        box.addView(sv, slp);

        final EditText nameEt = Ui.field(act, "插件名称，例如：小红书文案专家", 13);
        nameEt.setText(existing != null ? existing.name : "");
        form.addView(nameEt);
        final EditText descEt = Ui.field(act, "一句话简介（可选）", 13);
        descEt.setText(existing != null ? existing.desc : "");
        form.addView(descEt, Ui.lpw1());

        form.addView(Ui.tv(act, "标签颜色", 11, Ui.MUTED, false));
        final String[] colorSel = {existing != null ? existing.color : COLORS[0]};
        LinearLayout colorRow = Ui.hbox(act);
        for (final String c : COLORS) {
            TextView ctv = Ui.tv(act, c.equals(colorSel[0]) ? "●" : "○", 18, Color.parseColor(c), true);
            ctv.setGravity(android.view.Gravity.CENTER);
            ctv.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    colorSel[0] = c;
                    for (int i = 0; i < colorRow.getChildCount(); i++) {
                        TextView x = (TextView) colorRow.getChildAt(i);
                        String cc = COLORS[i];
                        x.setText(cc.equals(colorSel[0]) ? "●" : "○");
                    }
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(36), Ui.dp(32));
            colorRow.addView(ctv, lp);
        }
        form.addView(colorRow);

        form.addView(Ui.tv(act, "插件规则（注入给所有议员与主持人的提示词）", 12, Ui.SUB, false));
        EditText promptEt = Ui.area(act, "例如：本场所有营销文案必须适配小红书风格：标题带 emoji、短句分行、结尾给 5 个话题标签；并额外产出 data/标签库.csv。", 13, 6);
        promptEt.setMinLines(6); promptEt.setMaxLines(12);
        promptEt.setText(existing != null ? existing.prompt : "");
        form.addView(promptEt);

        final EditText finalPromptEt = promptEt;
        TextView save = Ui.gradBtn(act, "保存插件");
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String name = nameEt.getText().toString().trim();
                String prompt = finalPromptEt.getText().toString().trim();
                if (name.isEmpty() || prompt.isEmpty()) { act.toast("请填写插件名称和规则内容"); return; }
                Plugin p = existing != null ? existing : new Plugin();
                p.name = name; p.desc = descEt.getText().toString().trim();
                p.color = colorSel[0]; p.prompt = prompt;
                p.type = Plugin.TYPE_CUSTOM;
                new PluginManager(act).saveCustom(p);
                act.toast("已保存插件「" + name + "」");
                d.dismiss();
                refresh.run();
            }
        });
        box.addView(save);
        d.setContentView(box);
        d.show();
        if (d.getWindow() != null) {
            d.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            d.getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT, (int) (act.getResources().getDisplayMetrics().heightPixels * 0.85f));
            d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
    }

    private static void openImportDialog(final MainActivity act, final Runnable refresh) {
        final EditText input = Ui.area(act, "在这里粘贴插件 JSON（单对象或数组均可）…", 12, 7);
        LinearLayout box = Ui.vbox(act);
        box.setPadding(Ui.dp(16), Ui.dp(8), Ui.dp(16), 0);
        box.addView(input);
        sRefreshCb = refresh;
        new AlertDialog.Builder(act)
                .setTitle("导入插件 JSON")
                .setView(box)
                .setPositiveButton("直接导入", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dia, int which) {
                        doImport(act, input.getText().toString(), refresh);
                    }
                })
                .setNegativeButton("从手机文件选择", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dia, int which) {
                        try {
                            Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                            it.addCategory(Intent.CATEGORY_OPENABLE);
                            it.setType("*/*");
                            act.startActivityForResult(it, REQ_IMPORT_PLUGIN);
                        } catch (Exception e) { act.toast("无法打开文件选择器"); }
                    }
                })
                .show();
    }

    private static void doImport(MainActivity act, String text, Runnable refresh) {
        try {
            int n = new PluginManager(act).importJson(text);
            act.toast("成功导入 " + n + " 个插件");
            if (refresh != null) refresh.run();
        } catch (Exception e) {
            act.toast("导入失败：" + e.getMessage());
        }
    }

    public static void handleActivityResult(MainActivity act, int requestCode, int resultCode, Intent data) {
        if (requestCode != REQ_IMPORT_PLUGIN) return;
        Runnable cb = sRefreshCb;
        sRefreshCb = null;
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    InputStream in = act.getContentResolver().openInputStream(uri);
                    byte[] buf = new byte[65536];
                    int n = in.read(buf);
                    if (in != null) in.close();
                    if (n <= 0) throw new Exception("文件为空");
                    final String text = new String(buf, 0, n, "UTF-8");
                    act.ui.post(new Runnable() {
                        @Override public void run() { doImport(act, text, cb); }
                    });
                } catch (final Exception e) {
                    act.ui.post(new Runnable() {
                        @Override public void run() { act.toast("读取插件文件失败：" + e.getMessage()); }
                    });
                }
            }
        }, "plugin-import").start();
    }

    private static void exportPlugin(final MainActivity act, final Plugin p) {
        final String json = p.toJson(true).toString();
        String[] items = {"导出为 .json 文件分享", "复制 JSON 到剪贴板"};
        new AlertDialog.Builder(act).setTitle("导出插件「" + p.name + "」").setItems(items, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int which) {
                if (which == 1) {
                    ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("plugin", json));
                    act.toast("插件 JSON 已复制，可直接发给朋友导入");
                } else {
                    new Thread(new Runnable() {
                        @Override public void run() {
                            try {
                                File dir = new File(act.store.exportsDir(), "plugins");
                                //noinspection ResultOfMethodCallIgnored
                                dir.mkdirs();
                                File f = new File(dir, p.name.replaceAll("[\\\\/:*?\"<>|]", "_") + ".json");
                                FileStore.writeText(f, json);
                                act.ui.post(new Runnable() {
                                    @Override public void run() {
                                        act.shareUri(FileShareProvider.uriFor(act, "exports", "plugins/" + f.getName()), "application/json", f.getName());
                                    }
                                });
                            } catch (final Exception e) {
                                act.ui.post(new Runnable() {
                                    @Override public void run() { act.toast("导出失败：" + e.getMessage()); }
                                });
                            }
                        }
                    }, "plugin-export").start();
                }
            }
        }).show();
    }
}
