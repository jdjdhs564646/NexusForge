package com.aicouncil.hall;

import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.aicouncil.hall.CouncilEngine.Block;
import com.aicouncil.hall.CouncilEngine.Session;
import com.aicouncil.hall.CouncilEngine.Speech;
import com.aicouncil.hall.CouncilEngine.Task;

import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 议事页：议题输入 + 议员选择 + 实时议会时间线（纯原生 View）。 */
public class CouncilScreen extends Screen {

    private EditText topicEt, extraEt;
    private LinearLayout examplesRow, membersRow, timelineBox;
    private ScrollView scroll;
    private TextView startBtn, hostInfoTv, statusPill;
    private final TextView[] roundViews = new TextView[4];
    private int rounds = 2;
    private final LinkedHashSet<String> picked = new LinkedHashSet<String>();
    private final LinkedHashSet<String> pickedPlugins = new LinkedHashSet<String>();
    private boolean pluginsLoaded = false;
    private LinearLayout pluginRow;
    private CouncilEngine.Listener tlListener;
    private boolean pickedInit = false;
    private int lastConfigRev = -1;
    private Timeline tl;
    private boolean autoScroll = true;
    private Session rebuiltFor;

    private static final String[] EXAMPLE_TOPICS = {
            "给一家社区咖啡店做一套完整的开业营销方案：品牌定位、开业活动、宣传文案、预算都要",
            "用 Python 写一个带界面和说明文档的记账小工具，交付源码、使用说明和示例数据",
            "策划一场周末露营市集：活动方案、摊位招募、宣传文案、现场流程和预算表"
    };

    public CouncilScreen(MainActivity a) {
        super(a);
        rounds = Math.max(1, Math.min(4, a.config.rounds));

        // ---------- 顶栏 ----------
        LinearLayout header = Ui.hbox(a);
        header.setPadding(Ui.dp(18), Ui.dp(12), Ui.dp(18), Ui.dp(10));
        LinearLayout titleCol = Ui.vbox(a);
        titleCol.setLayoutParams(Ui.lpw1());
        TextView title = Ui.tv(a, "智创聚核", 24, Ui.TEXT, true);
        title.setLetterSpacing(0.02f);
        TextView subtitle = Ui.mono(a, "NEXUS FORGE  ·  NATIVE v2.6", 10, Ui.MUTED);
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stlp.setMargins(0, Ui.dp(2), 0, 0);
        titleCol.addView(title);
        titleCol.addView(subtitle, stlp);
        header.addView(titleCol);
        statusPill = Ui.mono(a, "● 就绪", 11, Ui.ACCENT);
        statusPill.setBackground(Ui.round(Ui.CARD2, 6));
        statusPill.setPadding(Ui.dp(9), Ui.dp(5), Ui.dp(9), Ui.dp(5));
        header.addView(statusPill);
        root.addView(header);
        root.addView(Ui.divider(a));

        // ---------- 滚动区 ----------
        scroll = new ScrollView(a);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout contentBox = Ui.vbox(a);
        contentBox.setPadding(Ui.dp(14), Ui.dp(4), Ui.dp(14), Ui.dp(28));
        scroll.addView(contentBox, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));

        // 议题卡
        LinearLayout card = Ui.card(a);
        card.setBackground(Ui.round(Ui.CARD, 12, Ui.LINE, 1));

        topicEt = Ui.area(a, "输入议题：想让这些 AI 一起讨论并做出什么？\n例如：给一家社区咖啡店做一套完整的开业营销方案", 15, 3);
        card.addView(topicEt, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        HorizontalScrollView exH = new HorizontalScrollView(a);
        exH.setHorizontalScrollBarEnabled(false);
        exH.setOverScrollMode(View.OVER_SCROLL_NEVER);
        examplesRow = Ui.hbox(a);
        String[] shortEx = {"咖啡店开业全案", "Python 记账工具", "露营市集策划"};
        for (int i = 0; i < shortEx.length; i++) {
            final String full = EXAMPLE_TOPICS[i];
            TextView chip = Ui.button(a, shortEx[i], Ui.rippleStroke(Ui.CARD2, 8, Ui.LINE, Ui.alpha(Ui.ACCENT, 45)), Ui.SUB, 12);
            chip.setPadding(Ui.dp(10), Ui.dp(6), Ui.dp(10), Ui.dp(6));
            chip.setTypeface(Typeface.DEFAULT);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    topicEt.setText(full);
                    topicEt.setSelection(topicEt.getText().length());
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, Ui.dp(8), 0);
            examplesRow.addView(chip, lp);
        }
        exH.addView(examplesRow, new HorizontalScrollView.LayoutParams(HorizontalScrollView.LayoutParams.WRAP_CONTENT, HorizontalScrollView.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams exLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        exLp.setMargins(0, Ui.dp(10), 0, 0);
        card.addView(exH, exLp);

        extraEt = Ui.field(a, "补充要求（可选）：受众、风格、格式、数量…", 13);
        LinearLayout.LayoutParams ex2 = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ex2.setMargins(0, Ui.dp(10), 0, 0);
        card.addView(extraEt, ex2);

        // 轮数
        LinearLayout rrow = Ui.hbox(a);
        rrow.addView(Ui.tv(a, "讨论轮数", 13, Ui.SUB, false));
        View flex = new View(a);
        rrow.addView(flex, new LinearLayout.LayoutParams(0, 1, 1f));
        LinearLayout seg = Ui.hbox(a);
        seg.setBackground(Ui.round(Ui.FIELD, 8, Ui.LINE, 1));
        seg.setPadding(Ui.dp(3), Ui.dp(3), Ui.dp(3), Ui.dp(3));
        for (int i = 1; i <= 4; i++) {
            final int r = i;
            TextView tv = Ui.tv(a, String.valueOf(i), 13, Ui.MUTED, true);
            tv.setGravity(Gravity.CENTER);
            tv.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(38), Ui.dp(30)));
            tv.setClickable(true);
            tv.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { rounds = r; refreshRounds(); }
            });
            seg.addView(tv);
            roundViews[i - 1] = tv;
        }
        rrow.addView(seg);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.setMargins(0, Ui.dp(12), 0, 0);
        card.addView(rrow, rlp);
        refreshRounds();

        // 议员
        LinearLayout mhead = Ui.hbox(a);
        mhead.addView(Ui.tv(a, "议员", 13, Ui.SUB, false));
        TextView mhint = Ui.tv(a, "点选参与本次议事的模型", 11, Ui.MUTED, false);
        mhint.setPadding(Ui.dp(8), 0, 0, 0);
        mhead.addView(mhint);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        mlp.setMargins(0, Ui.dp(12), 0, 0);
        card.addView(mhead, mlp);

        HorizontalScrollView mh = new HorizontalScrollView(a);
        mh.setHorizontalScrollBarEnabled(false);
        mh.setOverScrollMode(View.OVER_SCROLL_NEVER);
        membersRow = Ui.hbox(a);
        mh.addView(membersRow, new HorizontalScrollView.LayoutParams(HorizontalScrollView.LayoutParams.WRAP_CONTENT, HorizontalScrollView.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams mlp2 = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        mlp2.setMargins(0, Ui.dp(6), 0, 0);
        card.addView(mh, mlp2);

        hostInfoTv = Ui.tv(a, "", 11, Ui.MUTED, false);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hlp.setMargins(0, Ui.dp(8), 0, 0);
        card.addView(hostInfoTv, hlp);

        LinearLayout phead = Ui.hbox(a);
        phead.addView(Ui.tv(a, "插件", 13, Ui.SUB, false));
        TextView phint = Ui.tv(a, "勾选「原生 APK 工厂」可现场造原生 APP", 11, Ui.MUTED, false);
        phint.setPadding(Ui.dp(8), 0, 0, 0);
        phead.addView(phint);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        plp.setMargins(0, Ui.dp(14), 0, 0);
        card.addView(phead, plp);
        HorizontalScrollView phs = new HorizontalScrollView(a);
        phs.setHorizontalScrollBarEnabled(false);
        phs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        pluginRow = Ui.hbox(a);
        phs.addView(pluginRow, new HorizontalScrollView.LayoutParams(HorizontalScrollView.LayoutParams.WRAP_CONTENT, HorizontalScrollView.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams phlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        phlp.setMargins(0, Ui.dp(6), 0, 0);
        card.addView(phs, phlp);
        renderPluginChips();

        // 插件能力面板：彩色大卡 + 一句话说明，让插件一眼可见
        LinearLayout pnl = Ui.vbox(a);
        pnl.setPadding(Ui.dp(14), Ui.dp(14), Ui.dp(14), Ui.dp(14));
        pnl.setBackground(Ui.gradRipple(0xFF232B1A, 0xFF1A221D, 14));
        TextView ptitle = Ui.tv(a, "✨ 已挂载插件能力 · 点卡片可开关", 13.5f, Ui.TEXT, true);
        pnl.addView(ptitle);
        TextView psub = Ui.tv(a, "AI 绘画（免密钥联网出图）· 一页纸网页汇报卡 · 语音播报 · PDF · 原生 APK", 11.5f, 0xFFB6E018, false);
        psub.setPadding(0, Ui.dp(4), 0, 0);
        pnl.addView(psub);
        LinearLayout quickPlugins = Ui.hbox(a);
        String[][] qp = {{"builtin_image", "🎨 AI 绘画"}, {"builtin_webcard", "📰 汇报网页卡"}, {"builtin_tts", "🔊 语音播报"}};
        for (int qi = 0; qi < qp.length; qi++) {
            final String pidQ = qp[qi][0];
            com.aicouncil.hall.plugin.PluginManager pmQ = new com.aicouncil.hall.plugin.PluginManager(a);
            boolean onQ = pmQ.byId(pidQ) == null || pmQ.byId(pidQ).enabled;
            TextView bQ = Ui.tv(a, (onQ ? "✓ " : "+ ") + qp[qi][1], 12.5f, onQ ? 0xFF141815 : Ui.TEXT, true);
            bQ.setGravity(Gravity.CENTER);
            bQ.setPadding(Ui.dp(10), Ui.dp(10), Ui.dp(10), Ui.dp(10));
            bQ.setBackground(Ui.ripple(onQ ? 0xFFB6E018 : 0xFF2B342D, 10, 0x44B6E018));
            bQ.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    com.aicouncil.hall.plugin.PluginManager m = new com.aicouncil.hall.plugin.PluginManager(act);
                    com.aicouncil.hall.plugin.Plugin pl = m.byId(pidQ);
                    if (pl != null) {
                        m.setEnabled(pidQ, !pl.enabled);
                        pickedPlugins.clear();
                        for (com.aicouncil.hall.plugin.Plugin pp : m.all()) if (pp.enabled) pickedPlugins.add(pp.id);
                    }
                    act.recreate();
                }
            });
            LinearLayout.LayoutParams ql = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            ql.setMargins(qi == 0 ? 0 : Ui.dp(7), Ui.dp(10), 0, 0);
            quickPlugins.addView(bQ, ql);
        }
        pnl.addView(quickPlugins);
        LinearLayout.LayoutParams pnlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pnlp.setMargins(0, Ui.dp(12), 0, 0);
        card.addView(pnl, pnlp);

        startBtn = Ui.gradBtn(a, "开始议事  →");
        startBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onStartClicked(); }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.setMargins(0, Ui.dp(12), 0, 0);
        card.addView(startBtn, slp);

        View banner = buildMeetingBanner(a);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.setMargins(0, 0, 0, Ui.dp(12));
        contentBox.addView(banner, 0, blp);
        View matCard = buildMaterialBanner(a);
        LinearLayout.LayoutParams mCardLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        mCardLp.setMargins(0, 0, 0, Ui.dp(12));
        contentBox.addView(matCard, 1, mCardLp);
        contentBox.addView(card, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        timelineBox = Ui.vbox(a);
        contentBox.addView(timelineBox, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        tl = new Timeline();

        scroll.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            @Override public void onScrollChange(View v, int scrollX, int scrollY, int oldScrollX, int oldScrollY) {
                if (v != scroll || scrollY == oldScrollY) return;
                View child = scroll.getChildAt(0);
                if (child == null) return;
                int dist = child.getHeight() - (scroll.getHeight() + scrollY);
                autoScroll = dist < Ui.dp(180);
            }
        });

        tlListener = new CouncilEngine.Listener() {
            @Override public void onBlocksReset() {
                Session s = act.engine.session();
                tl.rebuild(s);
                rebuiltFor = s;
            }

            @Override public void onBlockAdded(Block b) {
                Session s = act.engine.session();
                if (s != null && rebuiltFor != s) {
                    tl.rebuild(s);
                    rebuiltFor = s;
                    scrollBottom();
                    return;
                }
                tl.addBlock(b);
                if (b.kind == CouncilEngine.BLK_STAGE) autoScroll = true;
                scrollBottom();
            }

            @Override public void onSpeechUpdated(Speech sp) { tl.updateSpeech(sp); }

            @Override public void onBlockUpdated(Block b) {
                if (b != null && b.kind == CouncilEngine.BLK_ARTIFACT) tl.updateArtifact(b);
            }

            @Override public void onTasksUpdated(Block planBlock) { tl.updatePlan(); }

            @Override public void onStatusChanged() { updateStartBtn(); }
        };
        act.engine.setListener(tlListener);
    }

    // ======================= 顶部交互 =======================

    private void refreshRounds() {
        for (int i = 0; i < 4; i++) {
            boolean sel = (i + 1) == rounds;
            roundViews[i].setBackground(sel ? Ui.round(Ui.ACCENT, 6) : null);
            roundViews[i].setTextColor(sel ? Ui.ON_ACCENT : Ui.MUTED);
            roundViews[i].setTypeface(Typeface.MONOSPACE, sel ? Typeface.BOLD : Typeface.NORMAL);
        }
    }

    private List<Member> selectedMembers(List<Member> all) {
        List<Member> ms = new ArrayList<Member>();
        for (Member m : all) if (picked.contains(m.key)) ms.add(m);
        return ms;
    }

    private void buildMembers() {
        membersRow.removeAllViews();
        final List<Member> all = act.config.availableMembers();
        if (!pickedInit || lastConfigRev != act.config.revision) {
            picked.clear();
            for (Member m : act.config.activeMembers()) picked.add(m.key);
            if (picked.isEmpty() && !pickedInit) for (Member m : all) picked.add(m.key);
            pickedInit = true;
            lastConfigRev = act.config.revision;
        }
        Set<String> valid = new HashSet<String>();
        for (Member m : all) valid.add(m.key);
        picked.retainAll(valid);

        if (all.isEmpty()) {
            LinearLayout box = Ui.vbox(act);
            TextView t = Ui.tv(act, "还没有可用的 AI 成员。\n到「设置」里填入任意一家服务商的 API Key，或添加一个自定义模型，就能召集议事。", 12, Ui.SUB, false);
            box.addView(t);
            TextView go = Ui.primaryBtn(act, "去配置模型");
            go.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { act.switchTab(MainActivity.TAB_SETTINGS); }
            });
            LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(Ui.dp(140), LinearLayout.LayoutParams.WRAP_CONTENT);
            glp.setMargins(0, Ui.dp(10), 0, 0);
            box.addView(go, glp);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(270), LinearLayout.LayoutParams.WRAP_CONTENT);
            membersRow.addView(box, blp);
        } else {
            for (final Member m : all) {
                final boolean sel = picked.contains(m.key);
                LinearLayout chip = Ui.hbox(act);
                if (sel) {
                    chip.setBackground(Ui.rippleStroke(Ui.blend(Ui.CARD2, Ui.ACCENT, 0.10f), 10, Ui.alpha(Ui.ACCENT, 135), Ui.alpha(Ui.ACCENT, 45)));
                } else {
                    chip.setBackground(Ui.rippleStroke(Ui.FIELD, 10, Ui.LINE, Ui.alpha(Ui.ACCENT, 35)));
                }
                chip.setPadding(Ui.dp(5), Ui.dp(4), Ui.dp(11), Ui.dp(4));
                chip.addView(Ui.avatar(act, m, 22));
                TextView nm = Ui.tv(act, m.chipName(), 12, sel ? Ui.TEXT : Ui.MUTED, sel);
                nm.setPadding(Ui.dp(6), 0, 0, 0);
                nm.setSingleLine(true);
                chip.addView(nm);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, 0, Ui.dp(8), 0);
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (picked.contains(m.key)) picked.remove(m.key); else picked.add(m.key);
                        buildMembers();
                    }
                });
                membersRow.addView(chip, lp);
            }
        }
        refreshHostInfo();
    }

    private void refreshHostInfo() {
        List<Member> all = act.config.availableMembers();
        List<Member> ms = selectedMembers(all);
        if (ms.isEmpty()) {
            hostInfoTv.setText("选择至少一位议员后即可开始");
        } else {
            Member host = act.config.pickHost(new ArrayList<Member>(ms));
            hostInfoTv.setText("主持人：" + host.chipName() + "　·　可在「设置」里更换默认主持人");
        }
    }

    private void renderPluginChips() {
        if (pluginRow == null) return;
        pluginRow.removeAllViews();
        com.aicouncil.hall.plugin.PluginManager pm = new com.aicouncil.hall.plugin.PluginManager(act);
        List<com.aicouncil.hall.plugin.Plugin> all = pm.all();
        String saved = act.getSharedPreferences("council_ui", 0).getString("picked_plugins", null);
        if (!pluginsLoaded) {
            pluginsLoaded = true;
            if (saved != null) {
                for (String id : saved.split(",")) if (!id.trim().isEmpty()) pickedPlugins.add(id.trim());
            } else {
                for (com.aicouncil.hall.plugin.Plugin p : all) if (p.enabled) pickedPlugins.add(p.id);
            }
        }
        for (final com.aicouncil.hall.plugin.Plugin p : all) {
            final String pid = p.id;
            final boolean on = pickedPlugins.contains(pid);
            int col;
            try { col = Color.parseColor(p.color); } catch (Exception e) { col = Ui.ACCENT; }
            TextView chip = Ui.tv(act, (on ? "✓ " : "") + p.name, 11.5f, on ? Ui.ACCENT : Ui.SUB, on);
            chip.setPadding(Ui.dp(10), Ui.dp(7), Ui.dp(10), Ui.dp(7));
            chip.setBackground(Ui.round(on ? Ui.alpha(Ui.ACCENT, 26) : Ui.FIELD, 8, on ? Ui.alpha(Ui.ACCENT, 140) : Ui.LINE, 1));
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (pickedPlugins.contains(pid)) pickedPlugins.remove(pid); else pickedPlugins.add(pid);
                    StringBuilder sb = new StringBuilder();
                    for (String id : pickedPlugins) { if (sb.length() > 0) sb.append(","); sb.append(id); }
                    act.getSharedPreferences("council_ui", 0).edit().putString("picked_plugins", sb.toString()).apply();
                    renderPluginChips();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, Ui.dp(8), 0);
            pluginRow.addView(chip, lp);
        }
        TextView hintManage = Ui.tv(act, "管理 ›", 11, Ui.ACCENT, false);
        hintManage.setPadding(Ui.dp(6), Ui.dp(7), Ui.dp(6), Ui.dp(7));
        hintManage.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { act.selectTab(2); } });
        pluginRow.addView(hintManage);
    }

    private void onStartClicked() {
        if (act.engine.isRunning()) {
            act.engine.abort();
            act.toast("正在停止…");
            return;
        }
        String topic = topicEt.getText().toString().trim();
        if (topic.isEmpty()) {
            act.toast("先写下议题");
            return;
        }
        List<Member> all = act.config.availableMembers();
        if (all.isEmpty()) {
            act.toast("还没有可用的 AI 成员，请先到「设置」配置");
            act.switchTab(MainActivity.TAB_SETTINGS);
            return;
        }
        List<Member> ms = selectedMembers(all);
        if (ms.isEmpty()) {
            act.toast("请至少选择一位议员");
            return;
        }
        act.config.setMembers(picked);
        act.config.rounds = rounds;
        act.config.save();
        Member host = act.config.pickHost(ms);
        act.hideKeyboard();
        topicEt.clearFocus();
        extraEt.clearFocus();
        autoScroll = true;
        rebuiltFor = null;
        tl.rebuild(null);
        scroll.post(new Runnable() {
            @Override public void run() { scroll.fullScroll(View.FOCUS_UP); }
        });
        act.engine.setListener(tlListener);
        act.engine.start(topic, extraEt.getText().toString(), rounds, ms, host, new ArrayList<String>(pickedPlugins));
    }

    private void updateStartBtn() {
        boolean running = act.engine.isRunning();
        Ui.pulse(statusPill, running);
        if (running) {
            startBtn.setText("停止议事");
            startBtn.setBackground(Ui.ripple(0xFF3D2522, 10, 0x55FFFFFF));
            startBtn.setTextColor(0xFFFFB4A2);
            statusPill.setText("● 议事中");
            statusPill.setTextColor(Ui.ACCENT);
        } else {
            startBtn.setText("开始议事  →");
            startBtn.setBackground(Ui.keyBg());
            startBtn.setTextColor(Ui.ON_ACCENT);
            Session s = act.engine.session();
            if (s == null) {
                statusPill.setText("● 就绪");
                statusPill.setTextColor(Ui.MUTED);
            } else if (s.status == CouncilEngine.DONE) {
                statusPill.setText("● 已完成");
                statusPill.setTextColor(Ui.GREEN);
            } else if (s.status == CouncilEngine.STOPPED) {
                statusPill.setText("● 已停止");
                statusPill.setTextColor(Ui.AMBER);
            } else {
                statusPill.setText("● 已中断");
                statusPill.setTextColor(Ui.RED);
            }
        }
    }

    private void scrollBottom() {
        if (!autoScroll) return;
        scroll.post(new Runnable() {
            @Override public void run() { scroll.fullScroll(View.FOCUS_DOWN); }
        });
    }

    private android.widget.FrameLayout buildMeetingBanner(final MainActivity a) {
        android.widget.FrameLayout wrap = new android.widget.FrameLayout(a);
        wrap.setBackground(Ui.rippleStroke(Ui.CARD, 12, Ui.alpha(Ui.ACCENT, 95), Ui.alpha(Ui.ACCENT, 28)));
        wrap.setClickable(true);
        wrap.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                a.startActivity(new android.content.Intent(a, MeetingActivity.class));
            }
        });
        LinearLayout b = Ui.hbox(a);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setPadding(Ui.dp(14), Ui.dp(13), Ui.dp(14), Ui.dp(13));
        android.widget.FrameLayout iconBox = new android.widget.FrameLayout(a);
        iconBox.setBackground(Ui.round(Ui.alpha(Ui.ACCENT, 24), 10));
        IconView ic = new IconView(a).setIconPath(Icons.get("group")).setColor(Ui.ACCENT);
        android.widget.FrameLayout.LayoutParams iclp = new android.widget.FrameLayout.LayoutParams(Ui.dp(22), Ui.dp(22), Gravity.CENTER);
        iconBox.addView(ic, iclp);
        LinearLayout.LayoutParams iblp = new LinearLayout.LayoutParams(Ui.dp(38), Ui.dp(38));
        iblp.setMargins(0, 0, Ui.dp(12), 0);
        b.addView(iconBox, iblp);
        LinearLayout col = Ui.vbox(a);
        col.setLayoutParams(Ui.lpw1());
        col.addView(Ui.tv(a, "进入会议 · 实时群聊", 15.5f, Ui.TEXT, true));
        TextView s = Ui.tv(a, "拉群点名 · 插话催办 · 现场编译 APK", 11.5f, Ui.MUTED, false);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.setMargins(0, Ui.dp(2), 0, 0);
        col.addView(s, slp);
        b.addView(col);
        TextView go = Ui.button(a, "进入 →", Ui.gradRipple(Ui.BTN_P_C1, Ui.BTN_P_C2, 8), Ui.ON_ACCENT, 12.5f);
        go.setPadding(Ui.dp(12), Ui.dp(8), Ui.dp(12), Ui.dp(8));
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                a.startActivity(new android.content.Intent(a, MeetingActivity.class));
            }
        });
        b.addView(go);
        wrap.addView(b);
        return wrap;
    }

    private View buildMaterialBanner(final MainActivity a) {
        LinearLayout card = Ui.card(a);
        card.setBackground(Ui.rippleStroke(Ui.CARD, 12, Ui.LINE, Ui.alpha(Ui.ACCENT, 30)));
        card.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(14), Ui.dp(12));
        card.setClickable(true);
        Ui.bouncy(card, 0.98f);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.startActivity(new android.content.Intent(a, MaterialSearchActivity.class)); }
        });
        LinearLayout row = Ui.hbox(a);
        android.widget.FrameLayout iconBox = new android.widget.FrameLayout(a);
        iconBox.setBackground(Ui.round(Ui.CARD2, 9));
        IconView ic = new IconView(a).setIconPath(Icons.get("materials")).setColor(Ui.ACCENT);
        android.widget.FrameLayout.LayoutParams iclp = new android.widget.FrameLayout.LayoutParams(Ui.dp(20), Ui.dp(20), Gravity.CENTER);
        iconBox.addView(ic, iclp);
        LinearLayout.LayoutParams iblp = new LinearLayout.LayoutParams(Ui.dp(36), Ui.dp(36));
        iblp.setMargins(0, 0, Ui.dp(12), 0);
        row.addView(iconBox, iblp);
        LinearLayout col = Ui.vbox(a);
        col.setLayoutParams(Ui.lpw1());
        col.addView(Ui.tv(a, "联网素材库", 14.5f, Ui.TEXT, true));
        TextView s = Ui.tv(a, "搜资料 · 开源参考 · 矢量图标", 11.5f, Ui.MUTED, false);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.setMargins(0, Ui.dp(2), 0, 0);
        col.addView(s, slp);
        row.addView(col);
        row.addView(Ui.mono(a, "WEB ›", 12, Ui.SUB));
        card.addView(row);
        return card;
    }

    public void setTopic(String s) {
        if (topicEt != null && s != null) {
            topicEt.setText(s);
            topicEt.setSelection(topicEt.getText().length());
        }
    }

    @Override
    public void onShow() {
        if (tlListener != null) act.engine.setListener(tlListener);
        renderPluginChips();
        buildMembers();
        updateStartBtn();
        Session s = act.engine.session();
        if (s != null && rebuiltFor != s) {
            tl.rebuild(s);
            rebuiltFor = s;
        }
    }

    // ======================= 时间线 =======================

    class Timeline {
        final Map<Speech, SpeechHolder> speeches = new HashMap<Speech, SpeechHolder>();
        final Map<Block, PlanHolder> plans = new HashMap<Block, PlanHolder>();
        final Set<Speech> pending = new HashSet<Speech>();
        final Map<Block, ArtifactHolder> artifactHolders = new HashMap<Block, ArtifactHolder>();
        final Handler h = new Handler(Looper.getMainLooper());

        void rebuild(Session s) {
            timelineBox.removeAllViews();
            speeches.clear();
            plans.clear();
            artifactHolders.clear();
            pending.remove(null);
            pending.clear();
            if (s == null) return;
            List<Block> copy;
            synchronized (s.blocks) { copy = new ArrayList<Block>(s.blocks); }
            for (Block b : copy) addBlockInternal(b, false);
        }

        void addBlock(Block b) {
            addBlockInternal(b, true);
        }

        void updateArtifact(Block b) {
            ArtifactHolder ah = artifactHolders.get(b);
            if (ah != null) ah.render();
        }

        private void addBlockInternal(Block b, boolean animate) {
            switch (b.kind) {
                case CouncilEngine.BLK_ARTIFACT: {
                    ArtifactHolder ah = new ArtifactHolder(b);
                    artifactHolders.put(b, ah);
                    timelineBox.addView(ah.box);
                    if (animate) Ui.popIn(ah.box, 0);
                    scrollBottom();
                    break;
                }
                case CouncilEngine.BLK_STAGE: {
                    View sv = stageView(b);
                    timelineBox.addView(sv);
                    if (animate) Ui.popIn(sv, 0);
                    break;
                }
                case CouncilEngine.BLK_SPEECH:
                case CouncilEngine.BLK_HOST: {
                    if (b.speech == null) break;
                    SpeechHolder hd = new SpeechHolder(b.speech);
                    speeches.put(b.speech, hd);
                    timelineBox.addView(hd.card);
                    if (animate) Ui.popIn(hd.card, 0);
                    hd.update();
                    break;
                }
                case CouncilEngine.BLK_PLAN: {
                    PlanHolder ph = new PlanHolder(b);
                    plans.put(b, ph);
                    timelineBox.addView(ph.card);
                    if (animate) Ui.popIn(ph.card, 0);
                    ph.update();
                    break;
                }
                case CouncilEngine.BLK_FINAL: {
                    View fv = finalView(b);
                    timelineBox.addView(fv);
                    if (animate) Ui.popIn(fv, 0);
                    break;
                }
            }
        }

        void updateSpeech(final Speech sp) {
            final SpeechHolder hd = speeches.get(sp);
            if (hd == null) return;
            long now = SystemClock.uptimeMillis();
            if (sp.status == CouncilEngine.SP_STREAM && now - hd.lastRender < 70) {
                if (pending.add(sp)) {
                    h.postDelayed(new Runnable() {
                        @Override public void run() {
                            pending.remove(sp);
                            SpeechHolder x = speeches.get(sp);
                            if (x != null) x.update();
                            scrollBottom();
                        }
                    }, 85);
                }
                return;
            }
            pending.remove(sp);
            hd.update();
            scrollBottom();
        }

        void updatePlan() {
            for (PlanHolder ph : plans.values()) ph.update();
        }
    }

    private View stageView(Block b) {
        LinearLayout box = Ui.vbox(act);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(22), 0, 0);
        box.setLayoutParams(lp);

        LinearLayout row = Ui.hbox(act);
        View bar = new View(act);
        bar.setBackground(Ui.round(Ui.ACCENT2, 2));
        row.addView(bar, new LinearLayout.LayoutParams(Ui.dp(4), Ui.dp(15)));
        TextView title = Ui.tv(act, b.title, 13, Ui.ACCENT, true);
        title.setLetterSpacing(0.04f);
        title.setPadding(Ui.dp(8), 0, 0, 0);
        row.addView(title);
        box.addView(row);

        if (b.sub != null && !b.sub.isEmpty()) {
            TextView sub = Ui.tv(act, b.sub, 11, Ui.MUTED, false);
            sub.setPadding(Ui.dp(12), Ui.dp(3), 0, 0);
            box.addView(sub);
        }
        return box;
    }

    // ----------------------- 发言卡片 -----------------------

    class SpeechHolder {
        final Speech sp;
        final LinearLayout card;
        final TextView statusTv, bodyTv, thinkToggle, thinkTv, errTv, retryTv;
        boolean thinkOpen = false;
        boolean celebrated = false;
        long lastRender = 0;
        String lastBody = null;

        SpeechHolder(final Speech sp) {
            this.sp = sp;
            final Member m = sp.m;
            boolean host = sp.isHost;
            card = Ui.vbox(act);
            card.setBackground(host
                    ? Ui.round(Ui.CARD, 16, Ui.alpha(Ui.GOLD, 110), 1)
                    : Ui.round(Ui.CARD, 16, Ui.alpha(m.colorInt(), 80), 1));
            card.setPadding(Ui.dp(12), Ui.dp(12), Ui.dp(12), Ui.dp(12));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            clp.setMargins(0, Ui.dp(10), 0, 0);
            card.setLayoutParams(clp);

            LinearLayout head = Ui.hbox(act);
            head.addView(Ui.avatar(act, m, 28));
            LinearLayout names = Ui.vbox(act);
            names.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            names.setPadding(Ui.dp(8), 0, Ui.dp(6), 0);
            TextView nameTv = Ui.tv(act, m.name, 14, Ui.TEXT, true);
            nameTv.setSingleLine(true);
            TextView subTv = Ui.tv(act, (host ? "主持人 · " : "") + m.model, 11, Ui.MUTED, false);
            subTv.setSingleLine(true);
            subTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            names.addView(nameTv);
            names.addView(subTv);
            head.addView(names);
            statusTv = Ui.tv(act, "等待中", 11, Ui.MUTED, false);
            head.addView(statusTv);
            card.addView(head);

            thinkToggle = Ui.tv(act, "查看思考过程 ▾", 11, Ui.ACCENT, false);
            thinkToggle.setPadding(0, Ui.dp(8), 0, 0);
            thinkToggle.setVisibility(View.GONE);
            thinkToggle.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    thinkOpen = !thinkOpen;
                    update();
                }
            });
            card.addView(thinkToggle);

            thinkTv = new TextView(act);
            thinkTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            thinkTv.setTextColor(0xFF94A3B8);
            thinkTv.setLineSpacing(Ui.dp(3), 1f);
            thinkTv.setBackground(Ui.round(Ui.FIELD, 10));
            thinkTv.setPadding(Ui.dp(10), Ui.dp(8), Ui.dp(10), Ui.dp(8));
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            tlp.setMargins(0, Ui.dp(6), 0, 0);
            thinkTv.setLayoutParams(tlp);
            thinkTv.setVisibility(View.GONE);
            card.addView(thinkTv);

            bodyTv = new TextView(act);
            bodyTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            bodyTv.setTextColor(Ui.TEXT);
            bodyTv.setLineSpacing(Ui.dp(4), 1f);
            bodyTv.setPadding(0, Ui.dp(8), 0, 0);
            bodyTv.setVisibility(View.GONE);
            card.addView(bodyTv);

            errTv = Ui.tv(act, "", 12, Ui.RED, false);
            errTv.setPadding(0, Ui.dp(8), 0, 0);
            errTv.setVisibility(View.GONE);
            card.addView(errTv);

            retryTv = Ui.button(act, "重试", Ui.rippleStroke(Ui.CARD2, 10, Ui.LINE, Ui.alpha(Ui.ACCENT, 45)), Ui.ACCENT, 12);
            retryTv.setPadding(Ui.dp(16), Ui.dp(6), Ui.dp(16), Ui.dp(6));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.setMargins(0, Ui.dp(8), 0, 0);
            retryTv.setLayoutParams(rlp);
            retryTv.setVisibility(View.GONE);
            retryTv.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (act.engine.isRunning()) { act.toast("议事进行中，请稍候"); return; }
                    if (sp.isHost) {
                        act.toast("正在让主持人重新总结…");
                        act.engine.retryHost();
                    } else {
                        act.engine.retrySpeech(sp);
                    }
                }
            });
            card.addView(retryTv);
        }

        void update() {
            lastRender = SystemClock.uptimeMillis();
            int st = sp.status;
            Ui.pulse(statusTv, st == CouncilEngine.SP_STREAM);
            if (st == CouncilEngine.SP_DONE && !celebrated) {
                celebrated = true;
                Ui.popBounce(card);
            } else if (st != CouncilEngine.SP_DONE) {
                celebrated = false;
            }
            if (st == CouncilEngine.SP_WAIT) {
                statusTv.setText("等待中");
                statusTv.setTextColor(Ui.MUTED);
            } else if (st == CouncilEngine.SP_STREAM) {
                statusTv.setText(sp.think != null && !sp.think.isEmpty() && (sp.text == null || sp.text.isEmpty()) ? "深度思考中…" : "发言中…");
                statusTv.setTextColor(Ui.ACCENT);
            } else if (st == CouncilEngine.SP_DONE) {
                statusTv.setText(sp.isHost ? "已总结" : "已发言");
                statusTv.setTextColor(Ui.GREEN);
            } else if (st == CouncilEngine.SP_ERR) {
                statusTv.setText("出错");
                statusTv.setTextColor(Ui.RED);
            } else {
                statusTv.setText("已停止");
                statusTv.setTextColor(Ui.AMBER);
            }

            String text = sp.text == null ? "" : sp.text;
            String display = sp.isHost ? CouncilEngine.stripHostPlan(text) : text;
            if (!display.equals(lastBody)) {
                lastBody = display;
                if (display.trim().isEmpty()) {
                    bodyTv.setVisibility(View.GONE);
                } else {
                    bodyTv.setVisibility(View.VISIBLE);
                    bodyTv.setText(Md.render(display));
                }
            }

            String think = sp.think == null ? "" : sp.think;
            if (think.isEmpty()) {
                thinkToggle.setVisibility(View.GONE);
                thinkTv.setVisibility(View.GONE);
            } else {
                thinkToggle.setVisibility(View.VISIBLE);
                thinkToggle.setText(thinkOpen ? "收起思考过程 ▴" : "查看思考过程（" + think.length() + " 字）▾");
                thinkTv.setVisibility(thinkOpen ? View.VISIBLE : View.GONE);
                if (thinkOpen) thinkTv.setText(think);
            }

            if (st == CouncilEngine.SP_ERR) {
                errTv.setVisibility(View.VISIBLE);
                errTv.setText(sp.error == null ? "请求失败" : sp.error);
            } else if (st == CouncilEngine.SP_STOP) {
                errTv.setVisibility(View.VISIBLE);
                errTv.setText("已停止");
            } else {
                errTv.setVisibility(View.GONE);
            }
            retryTv.setVisibility(st == CouncilEngine.SP_ERR || st == CouncilEngine.SP_STOP ? View.VISIBLE : View.GONE);
        }
    }

    // ----------------------- 交付计划卡片 -----------------------

    class PlanHolder {
        final Block block;
        final LinearLayout card;
        final LinearLayout rows;
        final TextView progressTv;

        PlanHolder(Block b) {
            this.block = b;
            card = Ui.card(act);
            card.setBackground(Ui.round(Ui.CARD, 16, Ui.alpha(Ui.ACCENT, 110), 1));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            clp.setMargins(0, Ui.dp(10), 0, 0);
            card.setLayoutParams(clp);

            LinearLayout head = Ui.hbox(act);
            TextView tag = Ui.tv(act, "▦ 交付计划", 12, Ui.ACCENT, true);
            tag.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            progressTv = Ui.tv(act, "", 12, Ui.SUB, true);
            head.addView(tag);
            head.addView(progressTv);
            card.addView(head);

            TextView proj = Ui.tv(act, b.planProject == null ? "" : b.planProject, 16, Ui.TEXT, true);
            proj.setPadding(0, Ui.dp(6), 0, 0);
            card.addView(proj);

            if (b.planSummary != null && !b.planSummary.isEmpty()) {
                TextView sum = Ui.tv(act, b.planSummary, 12, Ui.SUB, false);
                sum.setPadding(0, Ui.dp(4), 0, 0);
                card.addView(sum);
            }
            View div = Ui.divider(act);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(1));
            dlp.setMargins(0, Ui.dp(10), 0, Ui.dp(2));
            card.addView(div, dlp);

            rows = Ui.vbox(act);
            card.addView(rows, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }

        void update() {
            rows.removeAllViews();
            List<Task> tasks = block.tasks;
            if (tasks == null) return;
            int done = 0, err = 0, running = 0;
            for (Task t : tasks) {
                if (t.status == CouncilEngine.TK_DONE) done++;
                else if (t.status == CouncilEngine.TK_ERR) err++;
                else if (t.status == CouncilEngine.TK_RUN) running++;
            }
            progressTv.setText("已完成 " + done + "/" + tasks.size() + " 个文件");
            progressTv.setTextColor(done == tasks.size() && tasks.size() > 0 ? Ui.GREEN : Ui.SUB);

            for (final Task t : tasks) {
                LinearLayout row = Ui.hbox(act);
                row.setPadding(0, Ui.dp(9), 0, 0);
                String glyph;
                int color;
                String statusText;
                if (t.status == CouncilEngine.TK_DONE) {
                    glyph = "●"; color = Ui.GREEN;
                    int n = t.files.size();
                    statusText = n > 1 ? ("已写入 " + n + " 个文件") : "已写入";
                } else if (t.status == CouncilEngine.TK_RUN) {
                    glyph = "◐"; color = Ui.ACCENT; statusText = "撰写中…";
                } else if (t.status == CouncilEngine.TK_ERR) {
                    glyph = "✕"; color = Ui.RED;
                    statusText = "失败：" + (t.error == null ? "未知错误" : t.error);
                } else {
                    glyph = "○"; color = Ui.MUTED; statusText = "排队中";
                }
                TextView dot = Ui.tv(act, glyph, 13, color, true);
                dot.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(18), LinearLayout.LayoutParams.WRAP_CONTENT));
                row.addView(dot);

                LinearLayout col = Ui.vbox(act);
                col.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                TextView pathTv = Ui.tv(act, t.path, 12, t.status == CouncilEngine.TK_DONE ? Ui.TEXT : Ui.TEXT, false);
                pathTv.setTypeface(Typeface.MONOSPACE);
                pathTv.setSingleLine(true);
                pathTv.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
                TextView subTv = Ui.tv(act, (t.worker == null ? "" : t.worker.name) + " · " + statusText, 11, t.status == CouncilEngine.TK_ERR ? Ui.RED : Ui.MUTED, false);
                subTv.setSingleLine(true);
                subTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
                col.addView(pathTv);
                col.addView(subTv);
                row.addView(col);

                if (t.status == CouncilEngine.TK_DONE && !t.files.isEmpty()) {
                    row.setBackground(Ui.ripple(0x00000000, 8, 0x22FFFFFF));
                    row.setClickable(true);
                    row.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            openPreview(t.files.get(0));
                        }
                    });
                    TextView viewTv = Ui.tv(act, "查看", 11, Ui.ACCENT, false);
                    viewTv.setPadding(Ui.dp(8), 0, Ui.dp(2), 0);
                    row.addView(viewTv);
                }
                rows.addView(row, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            }
        }
    }

    private class ArtifactHolder {
        final Block b;
        final LinearLayout box;
        final LinearLayout card;
        final TextView iconTv, titleTv, subTv;
        final LinearLayout actions;

        ArtifactHolder(Block b) {
            this.b = b;
            box = Ui.vbox(act);
            card = Ui.card(act);
            card.setBackground(Ui.round(Ui.CARD, 20, Ui.alpha(Ui.ACCENT2, 150), 1));
            LinearLayout top = Ui.hbox(act);
            iconTv = Ui.tv(act, "⚙", 22, Ui.ACCENT, true);
            iconTv.setPadding(0, 0, Ui.dp(10), 0);
            top.addView(iconTv);
            LinearLayout col = Ui.vbox(act);
            col.setLayoutParams(Ui.lpw1());
            titleTv = Ui.tv(act, "", 14, Ui.TEXT, true);
            subTv = Ui.tv(act, "", 12, Ui.SUB, false);
            subTv.setPadding(0, Ui.dp(3), 0, 0);
            col.addView(titleTv); col.addView(subTv);
            top.addView(col);
            card.addView(top);
            actions = Ui.hbox(act);
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            alp.setMargins(0, Ui.dp(10), 0, 0);
            card.addView(actions, alp);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            blp.setMargins(0, Ui.dp(10), 0, Ui.dp(12));
            box.addView(card, blp);
            render();
        }

        void render() {
            titleTv.setText(b.title == null ? "" : b.title);
            subTv.setText(b.sub == null ? "" : b.sub);
            String sk = b.statusKey == null ? "" : b.statusKey;
            iconTv.setText("apk".equals(sk) || "image".equals(sk) ? "✓" : ("warn".equals(sk) ? "!" : "error".equals(sk) ? "!" : "audio".equals(sk) ? "♪" : "html".equals(sk) ? "◈" : "⚙"));
            iconTv.setTextColor("apk".equals(sk) || "image".equals(sk) || "audio".equals(sk) || "html".equals(sk) ? Ui.GREEN : ("warn".equals(sk) ? Ui.AMBER : "error".equals(sk) ? Ui.RED : Ui.ACCENT));
            card.setBackground(Ui.round(Ui.CARD, 20, "apk".equals(sk) ? Ui.alpha(Ui.GREEN, 150) : Ui.alpha(Ui.ACCENT2, 110), 1));
            actions.removeAllViews();
            Session sess = act.engine.session();
            final String pid = b.projectId != null && !b.projectId.isEmpty() ? b.projectId : (sess != null ? sess.projectId : null);
            if ("apk".equals(sk) && b.path != null && pid != null) {
                final String rel = b.path;
                TextView inst = Ui.primaryBtn(act, "安装 APK 到手机");
                inst.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { act.installApk(pid, rel); }
                });
                TextView share = Ui.ghostBtn(act, "分享安装包");
                share.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        act.shareUri(FileShareProvider.uriFor(act, "projects", pid + "/" + rel), "application/vnd.android.package-archive", new File(rel).getName());
                    }
                });
                actions.addView(inst, Ui.lpw1());
                LinearLayout.LayoutParams slp = Ui.lpw1(); slp.setMargins(Ui.dp(8), 0, 0, 0);
                actions.addView(share, slp);
            } else if ("pdf".equals(sk) && b.path != null && pid != null) {
                final String rel = b.path;
                TextView open = Ui.primaryBtn(act, "打开 PDF 报告");
                open.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { act.openPath(pid, rel, "application/pdf"); }
                });
                actions.addView(open, Ui.lpw1());
            } else if ("image".equals(sk) && b.path != null && pid != null) {
                final String rel = b.path;
                TextView open = Ui.primaryBtn(act, "查看图片");
                open.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { openPreview(rel); }
                });
                TextView share = Ui.ghostBtn(act, "分享");
                share.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        act.shareUri(FileShareProvider.uriFor(act, "projects", pid + "/" + rel), "image/jpeg", new File(rel).getName());
                    }
                });
                actions.addView(open, Ui.lpw1());
                LinearLayout.LayoutParams slp = Ui.lpw1(); slp.setMargins(Ui.dp(8), 0, 0, 0);
                actions.addView(share, slp);
            } else if ("audio".equals(sk) && b.path != null && pid != null) {
                final String rel = b.path;
                TextView open = Ui.primaryBtn(act, "播放语音");
                open.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { act.openPath(pid, rel, "audio/wav"); }
                });
                TextView share = Ui.ghostBtn(act, "分享");
                share.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        act.shareUri(FileShareProvider.uriFor(act, "projects", pid + "/" + rel), "audio/wav", new File(rel).getName());
                    }
                });
                actions.addView(open, Ui.lpw1());
                LinearLayout.LayoutParams slp = Ui.lpw1(); slp.setMargins(Ui.dp(8), 0, 0, 0);
                actions.addView(share, slp);
            } else if ("html".equals(sk) && b.path != null && pid != null) {
                final String rel = b.path;
                TextView open = Ui.primaryBtn(act, "用浏览器打开");
                open.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { act.openPath(pid, rel, "text/html"); }
                });
                TextView share = Ui.ghostBtn(act, "分享");
                share.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        act.shareUri(FileShareProvider.uriFor(act, "projects", pid + "/" + rel), "text/html", new File(rel).getName());
                    }
                });
                actions.addView(open, Ui.lpw1());
                LinearLayout.LayoutParams slp = Ui.lpw1(); slp.setMargins(Ui.dp(8), 0, 0, 0);
                actions.addView(share, slp);
            } else if ("error".equals(sk) && (b.path == null || !b.path.endsWith(".pdf"))) {
                TextView retry = Ui.ghostBtn(act, "重新编译源码生成 APK");
                retry.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { act.engine.retryCompileOnly(b); }
                });
                actions.addView(retry, Ui.lpw1());
            }
        }
    }

    private void openPreview(String relPath) {
        Session s = act.engine.session();
        if (s == null) return;
        PreviewDialog.show(act, s.projectId, relPath, new PreviewDialog.Listener() {
            @Override public void onDeleted() {
                tl.rebuild(act.engine.session());
                rebuiltFor = act.engine.session();
            }
        });
    }

    // ----------------------- 结束卡片 -----------------------

    private View finalView(Block b) {
        final Session s = act.engine.session();
        LinearLayout card = Ui.card(act);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.setMargins(0, Ui.dp(16), 0, 0);
        card.setLayoutParams(clp);

        if ("DONE".equals(b.title) && s != null) {
            card.setBackground(Ui.round(Ui.blend(Ui.CARD, Ui.GREEN, 0.08f), 18, Ui.alpha(Ui.GREEN, 110), 1));
            TextView title = Ui.tv(act, "🎉 议事完成", 17, Ui.TEXT, true);
            card.addView(title);
            String proj = "";
            List<Block> copy;
            synchronized (s.blocks) { copy = new ArrayList<Block>(s.blocks); }
            for (int i = copy.size() - 1; i >= 0; i--) {
                if (copy.get(i).kind == CouncilEngine.BLK_PLAN) { proj = copy.get(i).planProject == null ? "" : copy.get(i).planProject; break; }
            }
            StringBuilder sb = new StringBuilder();
            sb.append(s.members.size()).append(" 位议员 · ").append(s.rounds).append(" 轮讨论 · 共生成 ").append(b.sub);
            if (!proj.isEmpty()) sb.append("\n项目：").append(proj);
            TextView info = Ui.tv(act, sb.toString(), 13, Ui.SUB, false);
            info.setPadding(0, Ui.dp(6), 0, 0);
            card.addView(info);

            LinearLayout row = Ui.hbox(act);
            TextView view = Ui.primaryBtn(act, "查看文件");
            view.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    act.switchTab(MainActivity.TAB_FILES);
                    Screen fs = act.screen(MainActivity.TAB_FILES);
                    if (fs instanceof FilesScreen) ((FilesScreen) fs).openProject(s.projectId);
                }
            });
            TextView shareMemo = Ui.ghostBtn(act, "分享纪要");
            shareMemo.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    try {
                        File f = new File(act.store.projectDir(s.projectId), "议事纪要.md");
                        if (!f.exists()) { act.toast("纪要文件不存在"); return; }
                        act.shareUri(FileShareProvider.uriFor(act, "projects", s.projectId + "/议事纪要.md"), "text/markdown", "议事纪要.md");
                    } catch (Exception e) { act.toast("分享失败"); }
                }
            });
            TextView export = Ui.ghostBtn(act, "导出到手机");
            export.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Screen fs = act.screen(MainActivity.TAB_FILES);
                    if (fs instanceof FilesScreen) ((FilesScreen) fs).startExport(s.projectId);
                }
            });
            LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            p2.setMargins(Ui.dp(8), 0, 0, 0);
            LinearLayout.LayoutParams p3 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            p3.setMargins(Ui.dp(8), 0, 0, 0);
            row.addView(view, p1);
            row.addView(shareMemo, p2);
            row.addView(export, p3);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.setMargins(0, Ui.dp(12), 0, 0);
            card.addView(row, rlp);
        } else if ("STOPPED".equals(b.title)) {
            card.setBackground(Ui.round(Ui.blend(Ui.CARD, Ui.AMBER, 0.06f), 18, Ui.alpha(Ui.AMBER, 100), 1));
            card.addView(Ui.tv(act, "■ 议事已停止", 16, Ui.TEXT, true));
            TextView msg = Ui.tv(act, b.sub == null ? "" : b.sub, 13, Ui.SUB, false);
            msg.setPadding(0, Ui.dp(6), 0, 0);
            card.addView(msg);
            if (s != null) {
                TextView view = Ui.ghostBtn(act, "查看已生成的文件");
                view.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        act.switchTab(MainActivity.TAB_FILES);
                        Screen fs = act.screen(MainActivity.TAB_FILES);
                        if (fs instanceof FilesScreen) ((FilesScreen) fs).openProject(s.projectId);
                    }
                });
                LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                vlp.setMargins(0, Ui.dp(10), 0, 0);
                card.addView(view, vlp);
            }
        } else {
            card.setBackground(Ui.round(Ui.blend(Ui.CARD, Ui.RED, 0.07f), 18, Ui.alpha(Ui.RED, 110), 1));
            card.addView(Ui.tv(act, "⚠ 议事中断", 16, Ui.RED, true));
            TextView msg = Ui.tv(act, b.sub == null ? "未知错误" : b.sub, 13, Ui.RED, false);
            msg.setPadding(0, Ui.dp(6), 0, 0);
            card.addView(msg);
            TextView hint = Ui.tv(act, "可以点出错发言下方的「重试」；主持人失败时重试会自动接着分工出文件。也可以修改议题后重新开始。", 12, Ui.MUTED, false);
            hint.setPadding(0, Ui.dp(8), 0, 0);
            card.addView(hint);
        }
        return card;
    }
}
