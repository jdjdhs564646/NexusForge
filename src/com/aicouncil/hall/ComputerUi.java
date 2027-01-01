package com.aicouncil.hall;

import com.aicouncil.hall.ComputerHub.PcInfo;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 「添加电脑」UI：自动扫描局域网电脑、手动添加、模型挑选、电脑端开启教程。 */
public class ComputerUi {

    public static void renderSection(final MainActivity act, LinearLayout parent, final Runnable onChange) {
        final LinearLayout card = Ui.card(act);
        card.setBackground(Ui.round(Ui.CARD, 12, Ui.alpha(Ui.ACCENT, 90), 1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(12), 0, 0);
        card.setLayoutParams(lp);

        LinearLayout head = Ui.hbox(act);
        TextView badge = Ui.tv(act, "PC", 12, Color.WHITE, true);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(Ui.gradRipple(Ui.BTN_P_C1, Ui.BTN_P_C2, 8)); badge.setTextColor(Ui.ON_ACCENT);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(32), Ui.dp(32));
        blp.setMargins(0, 0, Ui.dp(10), 0);
        head.addView(badge, blp);

        LinearLayout titles = Ui.vbox(act);
        titles.setLayoutParams(Ui.lpw1());
        titles.addView(Ui.tv(act, "添加电脑（局域网算力）", 15, Ui.TEXT, true));
        titles.addView(Ui.tv(act, "电脑开着 Ollama 或 LM Studio，手机连同一 Wi-Fi，就能用电脑的显卡帮你跑模型", 11, Ui.MUTED, false));
        head.addView(titles);
        card.addView(head);

        List<JSONObject> saved = ComputerHub.savedList(act.config);
        if (!saved.isEmpty()) {
            for (int i = 0; i < saved.size(); i++) {
                card.addView(pcRow(act, saved.get(i), onChange));
            }
        } else {
            TextView empty = Ui.tv(act, "还没有添加电脑 · 点下方「自动搜索电脑」扫一下同一 Wi-Fi 下的电脑", 12, Ui.MUTED, false);
            empty.setPadding(0, Ui.dp(10), 0, Ui.dp(2));
            card.addView(empty);
        }

        LinearLayout btnRow = Ui.hbox(act);
        final TextView scanBtn = Ui.gradBtn(act, "📡 自动搜索电脑");
        scanBtn.setTextSize(14f);
        scanBtn.setBackground(Ui.keyBg()); scanBtn.setTextColor(Ui.ON_ACCENT);
        scanBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openScanDialog(act, onChange); }
        });
        TextView manualBtn = Ui.ghostBtn(act, "＋ 手动添加 IP");
        manualBtn.setTextSize(13f);
        manualBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        mlp.setMargins(Ui.dp(8), 0, 0, 0);
        slp.setMargins(0, Ui.dp(12), 0, 0);
        mlp.setMargins(Ui.dp(8), Ui.dp(12), 0, 0);
        scanBtn.setPadding(Ui.dp(8), Ui.dp(11), Ui.dp(8), Ui.dp(11));
        manualBtn.setPadding(Ui.dp(6), Ui.dp(11), Ui.dp(6), Ui.dp(11));
        btnRow.addView(scanBtn, slp);
        btnRow.addView(manualBtn, mlp);
        manualBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openManualDialog(act, onChange); }
        });
        card.addView(btnRow);

        TextView help = Ui.tv(act, "连不上电脑？点这里看 Ollama / LM Studio 开启局域网访问方法 →", 11.5f, Ui.ACCENT, false);
        help.setPadding(0, Ui.dp(11), 0, 0);
        help.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showPcHelpDialog(act); }
        });
        card.addView(help);

        parent.addView(card);
    }

    private static View pcRow(final MainActivity act, final JSONObject pc, final Runnable onChange) {
        final String id = pc.optString("id");
        LinearLayout rowBox = Ui.vbox(act);
        rowBox.setBackground(Ui.round(Ui.CARD2, 14, Ui.LINE, 1));
        rowBox.setPadding(Ui.dp(11), Ui.dp(10), Ui.dp(11), Ui.dp(10));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.setMargins(0, Ui.dp(10), 0, 0);
        rowBox.setLayoutParams(rlp);

        int joined = countPcJoinedModels(act.config, id);
        LinearLayout top = Ui.hbox(act);
        TextView dot = Ui.tv(act, "●", 12, Ui.SUB, false);
        dot.setPadding(0, 0, Ui.dp(6), 0);
        top.addView(dot);
        LinearLayout col = Ui.vbox(act);
        col.setLayoutParams(Ui.lpw1());
        TextView name = Ui.tv(act, pc.optString("name", "我的电脑"), 14, Ui.TEXT, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        TextView sub = Ui.tv(act, pc.optString("host") + ":" + pc.optInt("port") + " · " + ("ollama".equals(pc.optString("kind")) ? "Ollama" : "OpenAI 兼容") + " · 已启用 " + joined + " 个议员模型", 11, Ui.MUTED, false);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        col.addView(name);
        col.addView(sub);
        top.addView(col);
        rowBox.addView(top);

        LinearLayout btns = Ui.hbox(act);
        TextView pickBtn = Ui.pillBtn(act, "选模型", Ui.ACCENT);
        pickBtn.setPadding(Ui.dp(11), Ui.dp(6), Ui.dp(11), Ui.dp(6));
        pickBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openPcModelsDialog(act, pc, onChange); }
        });
        TextView testBtn = Ui.ghostBtn(act, "测试连接");
        testBtn.setPadding(Ui.dp(10), Ui.dp(6), Ui.dp(10), Ui.dp(6));
        testBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                final TextView statusDot = dot;
                statusDot.setTextColor(Ui.ACCENT);
                Ui.pulse(statusDot, true);
                act.toast("正在连接电脑 " + pc.optString("host") + "…");
                new Thread(new Runnable() {
                    @Override public void run() {
                        PcInfo info = ComputerHub.probe(pc.optString("host") + ":" + pc.optInt("port"), pc.optInt("port"), pc.optString("kind", "auto"), pc.optString("key", ""), 3000, 4000);
                        act.ui.post(new Runnable() {
                            @Override public void run() {
                                Ui.pulse(statusDot, false);
                                if (info != null) {
                                    statusDot.setTextColor(Ui.GREEN);
                                    Ui.popBounce(statusDot);
                                    act.toast("连接成功！电脑在线，共有 " + info.models.size() + " 个模型");
                                } else {
                                    statusDot.setTextColor(Ui.RED);
                                    act.toast("连不上这台电脑，请确认它已开机、连同一 Wi-Fi 并开启了局域网访问");
                                }
                            }
                        });
                    }
                }).start();
            }
        });
        TextView delBtn = Ui.ghostBtn(act, "删除");
        delBtn.setTextColor(Ui.RED);
        delBtn.setPadding(Ui.dp(10), Ui.dp(6), Ui.dp(10), Ui.dp(6));
        delBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                new AlertDialog.Builder(act)
                        .setTitle("删除电脑「" + pc.optString("name") + "」？")
                        .setMessage("会同时移除从这台电脑导入的模型和对应议员，不影响你手动添加的其他模型。")
                        .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                ComputerHub.removePc(act.config, id);
                                onChange.run();
                            }
                        })
                        .setNegativeButton("取消", null)
                        .show();
            }
        });
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p1.setMargins(0, Ui.dp(9), Ui.dp(7), 0);
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p2.setMargins(0, Ui.dp(9), Ui.dp(7), 0);
        LinearLayout.LayoutParams p3 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p3.setMargins(0, Ui.dp(9), 0, 0);
        btns.addView(pickBtn, p1);
        btns.addView(testBtn, p2);
        btns.addView(delBtn, p3);
        rowBox.addView(btns);
        return rowBox;
    }

    private static int countPcJoinedModels(Config cfg, String pcId) {
        int n = 0;
        for (JSONObject c : cfg.customList()) {
            if (pcId.equals(c.optString("pcId")) && cfg.isMember("custom:" + c.optString("id"))) n++;
        }
        return n;
    }

    // ---------------- 自动扫描弹窗 ----------------

    private static void openScanDialog(final MainActivity act, final Runnable onChange) {
        final Dialog d = new Dialog(act);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout box = Ui.vbox(act);
        box.setBackground(Ui.round(Ui.CARD, 22));
        box.setPadding(Ui.dp(16), Ui.dp(14), Ui.dp(16), Ui.dp(14));

        LinearLayout head = Ui.hbox(act);
        TextView title = Ui.tv(act, "自动搜索同一 Wi-Fi 下的电脑", 16, Ui.TEXT, true);
        title.setLayoutParams(Ui.lpw1());
        TextView close = Ui.tv(act, "✕", 16, Ui.SUB, false);
        close.setPadding(Ui.dp(8), Ui.dp(2), Ui.dp(2), Ui.dp(6));
        close.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { d.dismiss(); } });
        head.addView(title); head.addView(close);
        box.addView(head);

        LinearLayout statusRow = Ui.hbox(act);
        statusRow.setPadding(0, Ui.dp(8), 0, Ui.dp(4));
        final TextView pulseDot = Ui.tv(act, "●", 13, Ui.ACCENT, false);
        pulseDot.setPadding(0, 0, Ui.dp(7), 0);
        statusRow.addView(pulseDot);
        final TextView statusTv = Ui.tv(act, "正在搜索电脑上的 Ollama / LM Studio…", 12, Ui.SUB, false);
        statusTv.setLayoutParams(Ui.lpw1());
        statusRow.addView(statusTv);
        box.addView(statusRow);

        final ProgressBar bar = new ProgressBar(act, null, android.R.attr.progressBarStyleHorizontal);
        bar.setIndeterminate(true);
        bar.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(4));
        barLp.setMargins(0, Ui.dp(2), 0, Ui.dp(8));
        box.addView(bar, barLp);

        LinearLayout hintInputRow = Ui.hbox(act);
        final EditText directIpEt = Ui.field(act, "知道电脑 IP 可直接填这里（如 192.168.1.50）", 12.5f);
        directIpEt.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        LinearLayout.LayoutParams ipLp = Ui.lpw1();
        ipLp.setMargins(0, 0, Ui.dp(8), 0);
        hintInputRow.addView(directIpEt, ipLp);
        final TextView quickBtn = Ui.ghostBtn(act, "直连");
        quickBtn.setPadding(Ui.dp(12), Ui.dp(8), Ui.dp(12), Ui.dp(8));
        hintInputRow.addView(quickBtn);
        box.addView(hintInputRow);

        final ScrollView scroll = new ScrollView(act);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setPadding(0, Ui.dp(8), 0, Ui.dp(6));
        final LinearLayout results = Ui.vbox(act);
        scroll.addView(results);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scrollLp.setMargins(0, Ui.dp(4), 0, Ui.dp(10));
        box.addView(scroll, scrollLp);

        LinearLayout bottom = Ui.hbox(act);
        final TextView addAllBtn = Ui.gradBtn(act, "把搜到的全部加进来");
        addAllBtn.setTextSize(13.5f);
        addAllBtn.setPadding(Ui.dp(10), Ui.dp(10), Ui.dp(10), Ui.dp(10));
        addAllBtn.setBackground(Ui.keyBg()); addAllBtn.setTextColor(Ui.ON_ACCENT);
        TextView helpBtn = Ui.ghostBtn(act, "连不上？看教程");
        helpBtn.setTextSize(12.5f);
        helpBtn.setPadding(Ui.dp(10), Ui.dp(10), Ui.dp(10), Ui.dp(10));
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        hLp.setMargins(Ui.dp(8), 0, 0, 0);
        bottom.addView(addAllBtn, aLp);
        bottom.addView(helpBtn, hLp);
        box.addView(bottom);

        d.setContentView(box);

        final ComputerHub hub = new ComputerHub();
        final boolean[] closed = {false};
        final Map<String, PcInfo> foundMap = new HashMap<String, PcInfo>();
        final Map<String, TextView> addBtns = new HashMap<String, TextView>();

        final Runnable startFullScan = new Runnable() {
            @Override public void run() {
                results.removeAllViews();
                foundMap.clear();
                addBtns.clear();
                bar.setVisibility(View.VISIBLE);
                Ui.pulse(pulseDot, true);
                pulseDot.setTextColor(Ui.ACCENT);
                statusTv.setText("正在扫描局域网（192.168.* / 10.* 网段的 11434 与 1234 端口）…");
                List<String> subnets = ComputerHub.localSubnets(act);
                if (subnets.isEmpty() && (directIpEt.getText().toString().trim().isEmpty())) {
                    bar.setVisibility(View.GONE);
                    Ui.pulse(pulseDot, false);
                    pulseDot.setTextColor(Ui.AMBER);
                    statusTv.setText("没检测到 Wi-Fi 连接：请先连上家里的 Wi-Fi，或上方直接填写电脑 IP 点「直连」");
                    return;
                }
                startScanTask(act, d, hub, closed, foundMap, addBtns, results, statusTv, bar, pulseDot, directIpEt.getText().toString().trim(), null, onChange);
            }
        };

        quickBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String ip = directIpEt.getText().toString().trim();
                if (ip.isEmpty()) { act.toast("请先输入电脑 IP 地址"); return; }
                hub.cancel();
                Ui.pulse(pulseDot, true);
                pulseDot.setTextColor(Ui.ACCENT);
                bar.setVisibility(View.VISIBLE);
                statusTv.setText("正在直连 " + ip + " …");
                startScanTask(act, d, hub, closed, foundMap, addBtns, results, statusTv, bar, pulseDot, "", ip, onChange);
            }
        });
        addAllBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (foundMap.isEmpty()) { act.toast("还没搜到电脑，稍等几秒或手动填写 IP"); return; }
                int totalModels = 0, pcCount = 0;
                for (PcInfo info : foundMap.values()) {
                    if (info.models.isEmpty()) continue;
                    JSONObject pcObj = ComputerHub.upsertPc(act.config, info);
                    totalModels += ComputerHub.importModels(act.config, pcObj, info.models, true);
                    pcCount++;
                    TextView b = addBtns.get(info.id());
                    if (b != null) { b.setText("✓ 已加入"); b.setTextColor(Ui.GREEN); }
                }
                Ui.popBounce(addAllBtn);
                if (totalModels == 0) act.toast("搜到的电脑上没有可用模型（请先在电脑上 ollama pull 下载一个模型）");
                else act.toast("已把 " + pcCount + " 台电脑、共 " + totalModels + " 个模型加入议员！");
                onChange.run();
            }
        });
        helpBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { showPcHelpDialog(act); } });
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface dialog) {
                closed[0] = true;
                hub.cancel();
                Ui.pulse(pulseDot, false);
            }
        });

        d.show();
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, (int) (act.getResources().getDisplayMetrics().heightPixels * 0.86f));
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        startFullScan.run();
    }

    private static void startScanTask(final MainActivity act, final Dialog dialog, final ComputerHub hub, final boolean[] closed,
                                      final Map<String, PcInfo> foundMap, final Map<String, TextView> addBtns,
                                      final LinearLayout results, final TextView statusTv, final ProgressBar bar, final TextView pulseDot,
                                      final String manualHint, final String directOnly, final Runnable onChange) {
        // directOnly 非空时只直连该地址；否则走 hub 全网段扫描（manualHint 附加优先探测）
        if (directOnly != null && !directOnly.isEmpty()) {
            new Thread(new Runnable() {
                @Override public void run() {
                    final PcInfo info = ComputerHub.probe(directOnly, 11434, "auto", "", 3500, 4500);
                    act.ui.post(new Runnable() {
                        @Override public void run() {
                            if (closed[0]) return;
                            bar.setVisibility(View.GONE);
                            Ui.pulse(pulseDot, false);
                            if (info != null) {
                                statusTv.setText("找到了！点击「加入」把电脑上的模型加进议员");
                                pulseDot.setTextColor(Ui.GREEN);
                                addPcCard(act, results, info, foundMap, addBtns, onChange);
                            } else {
                                pulseDot.setTextColor(Ui.RED);
                                statusTv.setText("没连上 " + directOnly + "（检查 IP、端口和 Ollama 局域网开关）");
                            }
                        }
                    });
                }
            }).start();
            return;
        }

        hub.scanLan(act, manualHint, ComputerHub.savedList(act.config), new ComputerHub.ScanCallback() {
            @Override public void onFound(final PcInfo info) {
                act.ui.post(new Runnable() {
                    @Override public void run() {
                        if (closed[0]) return;
                        pulseDot.setTextColor(Ui.GREEN);
                        statusTv.setText("正在扫描，已发现 " + (foundMap.size() + 1) + " 台电脑…");
                        addPcCard(act, results, info, foundMap, addBtns, onChange);
                    }
                });
            }

            @Override public void onDone(final List<PcInfo> all, int scannedTargets, String subnetSummary) {
                act.ui.post(new Runnable() {
                    @Override public void run() {
                        if (closed[0]) return;
                        bar.setVisibility(View.GONE);
                        Ui.pulse(pulseDot, false);
                        if (all.isEmpty()) {
                            pulseDot.setTextColor(Ui.AMBER);
                            statusTv.setText("扫完 " + subnetSummary + " 没发现电脑。可在上方输入电脑 IP 点「直连」，或点右下角看电脑端开启方法");
                        } else {
                            pulseDot.setTextColor(Ui.GREEN);
                            statusTv.setText("搜索完成！共找到 " + all.size() + " 台电脑，勾选模型加入即可使用");
                            Ui.popBounce(statusTv);
                        }
                    }
                });
            }
        });
    }

    private static void addPcCard(final MainActivity act, LinearLayout results, final PcInfo info,
                                  Map<String, PcInfo> foundMap, Map<String, TextView> addBtns, final Runnable onChange) {
        foundMap.put(info.id(), info);
        final LinearLayout pcCard = Ui.vbox(act);
        pcCard.setBackground(Ui.round(Ui.CARD2, 10, Ui.alpha(Ui.ACCENT, 110), 1));
        pcCard.setPadding(Ui.dp(11), Ui.dp(10), Ui.dp(11), Ui.dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, Ui.dp(8));
        pcCard.setLayoutParams(lp);

        LinearLayout top = Ui.hbox(act);
        LinearLayout col = Ui.vbox(act);
        col.setLayoutParams(Ui.lpw1());
        TextView t = Ui.tv(act, "🖥 " + info.host + ":" + info.port + "（" + info.label() + "）", 14, Ui.TEXT, true);
        TextView sub = Ui.tv(act, info.models.isEmpty() ? "在线（当前没有已下载的模型）" : ("发现 " + info.models.size() + " 个模型：" + joinPreview(info.models, 3)), 11.5f, Ui.MUTED, false);
        sub.setMaxLines(2);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(t); col.addView(sub);
        top.addView(col);
        pcCard.addView(top);

        LinearLayout row = Ui.hbox(act);
        TextView pick = Ui.pillBtn(act, "挑选模型", Ui.ACCENT);
        pick.setPadding(Ui.dp(11), Ui.dp(6), Ui.dp(11), Ui.dp(6));
        pick.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (info.models.isEmpty()) { act.toast("这台电脑还没下载模型"); return; }
                JSONObject pcObj = ComputerHub.upsertPc(act.config, info);
                showModelMultiSelect(act, pcObj, info.models, true, onChange);
            }
        });
        final TextView addOne = Ui.ghostBtn(act, "一键全部加入");
        addOne.setPadding(Ui.dp(11), Ui.dp(6), Ui.dp(11), Ui.dp(6));
        addOne.setTextColor(Ui.GREEN);
        addOne.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (info.models.isEmpty()) { act.toast("电脑上还没有模型，先在电脑上运行 ollama pull qwen2.5:7b"); return; }
                JSONObject pcObj = ComputerHub.upsertPc(act.config, info);
                int n = ComputerHub.importModels(act.config, pcObj, info.models, true);
                addOne.setText("✓ 已加入 " + n + " 个");
                addOne.setTextColor(Ui.GREEN);
                Ui.popBounce(addOne);
                onChange.run();
            }
        });
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        b1.setMargins(0, Ui.dp(8), Ui.dp(8), 0);
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        b2.setMargins(0, Ui.dp(8), 0, 0);
        row.addView(pick, b1);
        row.addView(addOne, b2);
        pcCard.addView(row);

        results.addView(pcCard);
        addBtns.put(info.id(), addOne);
        Ui.popIn(pcCard, 0);
    }

    private static String joinPreview(List<String> list, int max) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size() && i < max; i++) {
            if (i > 0) sb.append("、");
            sb.append(ComputerHub.shortModelName(list.get(i)));
        }
        if (list.size() > max) sb.append(" 等");
        return sb.toString();
    }

    // ---------------- 手动添加弹窗 ----------------

    private static void openManualDialog(final MainActivity act, final Runnable onChange) {
        final Dialog d = new Dialog(act);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout box = Ui.vbox(act);
        box.setBackground(Ui.round(Ui.CARD, 22));
        box.setPadding(Ui.dp(16), Ui.dp(14), Ui.dp(16), Ui.dp(14));

        LinearLayout head = Ui.hbox(act);
        TextView title = Ui.tv(act, "手动添加电脑", 16, Ui.TEXT, true);
        title.setLayoutParams(Ui.lpw1());
        TextView close = Ui.tv(act, "✕", 16, Ui.SUB, false);
        close.setPadding(Ui.dp(8), Ui.dp(2), Ui.dp(2), Ui.dp(6));
        close.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { d.dismiss(); } });
        head.addView(title); head.addView(close);
        box.addView(head);

        final EditText nameEt = Ui.field(act, "电脑昵称（如：书房台式机、公司电脑）", 13.5f);
        nameEt.setText("我的电脑");
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        l1.setMargins(0, Ui.dp(12), 0, 0);
        box.addView(nameEt, l1);

        final EditText ipEt = Ui.field(act, "电脑 IP 地址（如 192.168.1.100，也可带端口）", 13.5f);
        ipEt.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        l2.setMargins(0, Ui.dp(9), 0, 0);
        box.addView(ipEt, l2);

        final String[] kind = {"auto"};
        final LinearLayout seg = Ui.hbox(act);
        seg.setBackground(Ui.round(Ui.FIELD, 12));
        seg.setPadding(Ui.dp(4), Ui.dp(4), Ui.dp(4), Ui.dp(4));
        final TextView sAuto = segBtn(act, "自动识别", true);
        final TextView sOllama = segBtn(act, "Ollama", false);
        final TextView sOpenai = segBtn(act, "LM Studio / 兼容", false);
        seg.addView(sAuto, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        seg.addView(sOllama, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        seg.addView(sOpenai, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f));
        final Runnable refreshSeg = new Runnable() {
            @Override public void run() {
                paintSeg(sAuto, "auto".equals(kind[0]));
                paintSeg(sOllama, "ollama".equals(kind[0]));
                paintSeg(sOpenai, "openai".equals(kind[0]));
            }
        };
        sAuto.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { kind[0] = "auto"; refreshSeg.run(); } });
        sOllama.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { kind[0] = "ollama"; refreshSeg.run(); } });
        sOpenai.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { kind[0] = "openai"; refreshSeg.run(); } });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.setMargins(0, Ui.dp(10), 0, 0);
        box.addView(seg, slp);

        final EditText portEt = Ui.field(act, "端口（Ollama 默认 11434，LM Studio 默认 1234）", 13.5f);
        portEt.setInputType(InputType.TYPE_CLASS_NUMBER);
        portEt.setText("11434");
        sOpenai.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                kind[0] = "openai"; refreshSeg.run();
                if ("11434".equals(portEt.getText().toString().trim())) portEt.setText("1234");
            }
        });
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.setMargins(0, Ui.dp(9), 0, 0);
        box.addView(portEt, plp);

        final EditText keyEt = Ui.passwordField(act, "API Key（本地电脑无鉴权可留空）", 13);
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        klp.setMargins(0, Ui.dp(9), 0, 0);
        box.addView(keyEt, klp);

        final TextView resTv = Ui.tv(act, "", 12, Ui.SUB, false);
        resTv.setPadding(0, Ui.dp(10), 0, Ui.dp(8));
        box.addView(resTv);

        final TextView connBtn = Ui.gradBtn(act, "连接电脑并读取模型");
        connBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String rawIp = ipEt.getText().toString().trim();
                if (rawIp.isEmpty()) { act.toast("请填写电脑 IP 地址"); return; }
                int port = 11434;
                try { port = Integer.parseInt(portEt.getText().toString().trim()); } catch (Exception ignored) { }
                final String hp;
                String[] parsed = ComputerHub.parseHostPort(rawIp, port);
                hp = parsed[0] + ":" + parsed[1];
                final int pFinal = Integer.parseInt(parsed[1]);
                final String kFinal = kind[0];
                final String keyFinal = keyEt.getText().toString().trim();
                final String nameFinal = nameEt.getText().toString().trim();

                connBtn.setEnabled(false);
                connBtn.setText("正在连接电脑…");
                resTv.setTextColor(Ui.ACCENT);
                resTv.setText("正在连接 " + hp + "，读取模型列表…");
                Ui.pulse(resTv, true);

                new Thread(new Runnable() {
                    @Override public void run() {
                        final PcInfo info = ComputerHub.probe(hp, pFinal, kFinal, keyFinal, 4500, 5500);
                        act.ui.post(new Runnable() {
                            @Override public void run() {
                                Ui.pulse(resTv, false);
                                connBtn.setEnabled(true);
                                connBtn.setText("连接电脑并读取模型");
                                if (info == null) {
                                    resTv.setTextColor(Ui.RED);
                                    resTv.setText("连接失败：请确认手机与电脑在同一 Wi-Fi、电脑已启动模型服务、防火墙放行该端口。");
                                    return;
                                }
                                info.key = keyFinal;
                                info.name = nameFinal.isEmpty() ? info.name : nameFinal;
                                resTv.setTextColor(Ui.GREEN);
                                resTv.setText("连接成功！识别为 " + info.label() + "，发现 " + info.models.size() + " 个模型");
                                if (info.models.isEmpty()) {
                                    act.toast("电脑在线，但还没有下载任何模型（Ollama 可先执行 ollama pull qwen2.5:7b）");
                                    JSONObject pcObj = ComputerHub.upsertPc(act.config, info);
                                    onChange.run();
                                    d.dismiss();
                                    return;
                                }
                                d.dismiss();
                                showModelMultiSelect(act, ComputerHub.upsertPc(act.config, info), info.models, true, onChange);
                            }
                        });
                    }
                }).start();
            }
        });
        box.addView(connBtn);

        d.setContentView(box);
        d.show();
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private static TextView segBtn(MainActivity act, String text, boolean sel) {
        TextView t = Ui.tv(act, text, 11.5f, sel ? Color.WHITE : Ui.MUTED, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, Ui.dp(8), 0, Ui.dp(8));
        paintSeg(t, sel);
        Ui.bouncy(t);
        return t;
    }

    private static void paintSeg(TextView t, boolean sel) {
        t.setBackground(Ui.round(sel ? Ui.ACCENT : 0x00000000, 9));
        t.setTextColor(sel ? Color.WHITE : Ui.MUTED);
    }

    // ---------------- 从已保存电脑挑选模型 ----------------

    private static void openPcModelsDialog(final MainActivity act, final JSONObject pcObj, final Runnable onChange) {
        act.toast("正在读取电脑模型列表…");
        new Thread(new Runnable() {
            @Override public void run() {
                final PcInfo info = ComputerHub.probe(pcObj.optString("host") + ":" + pcObj.optInt("port"), pcObj.optInt("port"), pcObj.optString("kind", "auto"), pcObj.optString("key", ""), 4000, 5000);
                act.ui.post(new Runnable() {
                    @Override public void run() {
                        if (info == null) {
                            act.toast("电脑当前离线或连接失败");
                            return;
                        }
                        if (info.models.isEmpty()) { act.toast("电脑上还没有模型"); return; }
                        showModelMultiSelect(act, pcObj, info.models, true, onChange);
                    }
                });
            }
        }).start();
    }

    private static void showModelMultiSelect(final MainActivity act, final JSONObject pcObj, final List<String> models,
                                             final boolean defaultCheckAll, final Runnable onChange) {
        final int n = models.size();
        final String[] items = new String[n];
        final boolean[] checked = new boolean[n];
        String pcId = pcObj.optString("id");
        int joinedCount = 0;
        for (int i = 0; i < n; i++) {
            String m = models.get(i);
            String cid = ComputerHub.customIdFor(pcId, m);
            boolean joined = act.config.isMember("custom:" + cid);
            checked[i] = joined || (defaultCheckAll && joinedCount == 0);
            if (joined) joinedCount++;
            items[i] = m;
        }
        if (joinedCount == 0 && defaultCheckAll) for (int i = 0; i < n; i++) checked[i] = true;

        new AlertDialog.Builder(act)
                .setTitle("勾选要在议事厅里启用的电脑模型")
                .setMultiChoiceItems(items, checked, new DialogInterface.OnMultiChoiceClickListener() {
                    @Override public void onClick(DialogInterface d, int which, boolean isChecked) { checked[which] = isChecked; }
                })
                .setPositiveButton("确定启用", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        List<String> chosen = new ArrayList<String>();
                        for (int i = 0; i < n; i++) {
                            String m = models.get(i);
                            String cid = ComputerHub.customIdFor(pcObj.optString("id"), m);
                            if (checked[i]) chosen.add(m);
                            else act.config.removeMember("custom:" + cid);
                        }
                        int count = ComputerHub.importModels(act.config, pcObj, chosen, true);
                        act.toast("已启用这台电脑的 " + count + " 个模型作为议员（可在首页「议员」里查看）");
                        onChange.run();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ---------------- 电脑端开启教程 ----------------

    private static void showPcHelpDialog(final MainActivity act) {
        LinearLayout box = Ui.vbox(act);
        box.setPadding(Ui.dp(20), Ui.dp(18), Ui.dp(20), Ui.dp(12));

        TextView t1 = Ui.tv(act, "① 电脑上安装并启动 Ollama（最常见）", 14, Ui.TEXT, true);
        TextView p1 = Ui.tv(act, "电脑去 ollama.com 下载安装后，先下载一个模型（在电脑终端/CMD 执行）：", 12.5f, Ui.SUB, false);
        TextView cmd1 = codeBox(act, "ollama pull qwen2.5:7b");

        TextView t2 = Ui.tv(act, "② 关键一步：让 Ollama 允许手机连接（默认只监听本机 127.0.0.1，手机直接连会失败！）", 13.5f, Ui.AMBER, true);
        t2.setPadding(0, Ui.dp(12), 0, Ui.dp(4));
        TextView p2 = Ui.tv(act, "• Windows：在开始菜单搜「环境变量」→「编辑系统环境变量」→ 新建用户变量：\n变量名：OLLAMA_HOST\n变量值：0.0.0.0:11434\n保存后彻底退出右下角 Ollama 图标并重新打开 Ollama。\n\n• macOS：退出菜单栏 Ollama 后，在终端执行下面命令再启动：", 12.5f, Ui.SUB, false);
        TextView cmd2 = codeBox(act, "launchctl setenv OLLAMA_HOST 0.0.0.0:11434");
        TextView p3 = Ui.tv(act, "Linux 可执行：OLLAMA_HOST=0.0.0.0:11434 ollama serve", 12, Ui.SUB, false);
        p3.setPadding(0, Ui.dp(6), 0, 0);

        TextView t3 = Ui.tv(act, "③ 如果用 LM Studio（更简单）", 14, Ui.TEXT, true);
        t3.setPadding(0, Ui.dp(12), 0, Ui.dp(4));
        TextView p4 = Ui.tv(act, "打开 LM Studio → 左侧「本地服务器 / Developer」→ 打开右上角 Server 开关 → 勾选「Serve on local network / 局域网内可访问」（或把 Bind 改为 0.0.0.0）→ 默认端口 1234。然后在 App 里手动添加电脑选「LM Studio / 兼容」。", 12.5f, Ui.SUB, false);

        TextView t4 = Ui.tv(act, "④ 确认手机与电脑连着同一个 Wi-Fi（不要用手机流量/5G 直连电脑内网 IP），电脑防火墙若提示「是否允许网络访问」请点允许。查看电脑 IP：Windows 终端输入 ipconfig 看「IPv4 地址」。", 12, Ui.MUTED, false);
        t4.setPadding(0, Ui.dp(10), 0, 0);

        box.addView(t1); box.addView(p1); box.addView(cmd1);
        box.addView(t2); box.addView(p2); box.addView(cmd2);
        box.addView(p3); box.addView(t3); box.addView(p4); box.addView(t4);

        ScrollView sv = new ScrollView(act);
        sv.addView(box);

        TextView copyBtn = Ui.primaryBtn(act, "复制 OLLAMA_HOST 设置值（0.0.0.0:11434）");
        copyBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("OLLAMA_HOST", "0.0.0.0:11434"));
                act.toast("已复制 0.0.0.0:11434，可发到电脑微信/QQ 文件助手粘贴");
            }
        });

        copyBtn.setPadding(Ui.dp(10), Ui.dp(10), Ui.dp(10), Ui.dp(10));
        LinearLayout.LayoutParams cbl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cbl.setMargins(0, Ui.dp(14), 0, Ui.dp(4));
        box.addView(copyBtn, cbl);

        new AlertDialog.Builder(act)
                .setTitle("电脑端开启局域网访问教程")
                .setView(sv)
                .setNegativeButton("知道了", null)
                .show();
    }

    private static TextView codeBox(MainActivity act, String text) {
        TextView tv = Ui.tv(act, text, 12, Ui.ACCENT, true);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextIsSelectable(true);
        tv.setBackground(Ui.round(Ui.FIELD, 10, Ui.LINE, 1));
        tv.setPadding(Ui.dp(10), Ui.dp(8), Ui.dp(10), Ui.dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(6), 0, 0);
        tv.setLayoutParams(lp);
        return tv;
    }
}
