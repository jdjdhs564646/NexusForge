package com.aicouncil.hall;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 「进入会议」群聊界面：拉模型进群，群主随时发言、点名、催进度、一键催做原生 APK。 */
public class MeetingActivity extends Activity implements MeetingEngine.Listener {

    private static MeetingEngine sEngine;
    private MeetingEngine engine;
    private LinearLayout typingBar;
    private final Set<MeetingEngine.ChatMsg> celebratedApks = java.util.Collections.newSetFromMap(new IdentityHashMap<MeetingEngine.ChatMsg, Boolean>());
    public static MeetingEngine getSharedEngine() { return sEngine; }

    private LinearLayout chatBox, memberStrip, quickRow;
    private ScrollView chatScroll;
    private TextView titleTv, subTv, targetHintTv, stopBtn;
    private EditText inputEt;

    private final Map<MeetingEngine.ChatMsg, ViewHolder> vhMap = new IdentityHashMap<MeetingEngine.ChatMsg, ViewHolder>();

    private static class ViewHolder {
        View root;
        TextView body, sub, status, title;
        LinearLayout btnRow;
        TextView btn1, btn2;
    }

    private final Set<String> mentionKeys = new HashSet<String>();
    private boolean mentionAll = false;
    private boolean autoScroll = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.applyTheme(this);
        applyBars();
        Window w = getWindow();
        if (w != null) w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        if (sEngine == null) {
            sEngine = new MeetingEngine(getApplicationContext(), new android.os.Handler(android.os.Looper.getMainLooper()),
                    Config.load(getApplicationContext()), new FileStore(getApplicationContext()));
        }
        engine = sEngine;
        engine.cfg = MainActivity.getSharedConfig(engine.cfg);
        engine.listener = this;

        LinearLayout root = Ui.vbox(this);
        root.setBackgroundColor(Ui.BG);

        // 顶栏
        LinearLayout topBar = Ui.hbox(this);
        topBar.setBackgroundColor(Ui.CARD);
        topBar.setPadding(Ui.dp(8), Ui.dp(10), Ui.dp(12), Ui.dp(10));
        topBar.setElevation(Ui.dp(6));

        TextView back = Ui.tv(this, "‹", 30, Ui.TEXT, false);
        back.setGravity(Gravity.CENTER);
        back.setPadding(Ui.dp(8), 0, Ui.dp(8), 0);
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        topBar.addView(back);

        LinearLayout titleCol = Ui.vbox(this);
        titleCol.setLayoutParams(Ui.lpw1());
        titleTv = Ui.tv(this, "AI 会议群聊", 17, Ui.TEXT, true);
        subTv = Ui.tv(this, "拉模型进群 · 随时说话催进度", 11, Ui.MUTED, false);
        titleCol.addView(titleTv); titleCol.addView(subTv);
        topBar.addView(titleCol);

        TextView filesBtn = Ui.pillBtn(this, "文件", Ui.ACCENT);
        filesBtn.setPadding(Ui.dp(10), Ui.dp(7), Ui.dp(10), Ui.dp(7));
        filesBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openProjectFiles(); } });
        topBar.addView(filesBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView matBtn = Ui.pillBtn(this, "素材", 0xFF8B5CF6);
        matBtn.setPadding(Ui.dp(10), Ui.dp(7), Ui.dp(10), Ui.dp(7));
        matBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            startActivity(new Intent(MeetingActivity.this, MaterialSearchActivity.class).putExtra("from_meeting", true));
        } });
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.setMargins(Ui.dp(6), 0, 0, 0);
        topBar.addView(matBtn, mlp);

        TextView pullBtn = Ui.pillBtn(this, "拉人", 0xFF06B6D4);
        pullBtn.setPadding(Ui.dp(10), Ui.dp(7), Ui.dp(10), Ui.dp(7));
        pullBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openPullDialog(); } });
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.setMargins(Ui.dp(6), 0, Ui.dp(6), 0);
        topBar.addView(pullBtn, plp);

        TextView newBtn = Ui.pillBtn(this, "新会议", Ui.GREEN);
        newBtn.setPadding(Ui.dp(10), Ui.dp(7), Ui.dp(10), Ui.dp(7));
        newBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openStartDialog(); } });
        topBar.addView(newBtn);
        root.addView(topBar);

        // 成员点名横条
        LinearLayout stripWrap = Ui.vbox(this);
        stripWrap.setBackgroundColor(Ui.BG);
        stripWrap.setPadding(0, Ui.dp(8), 0, 0);
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        memberStrip = Ui.hbox(this);
        memberStrip.setPadding(Ui.dp(12), 0, Ui.dp(12), 0);
        hsv.addView(memberStrip);
        stripWrap.addView(hsv);

        targetHintTv = Ui.tv(this, "", 11, Ui.MUTED, false);
        targetHintTv.setPadding(Ui.dp(14), Ui.dp(3), Ui.dp(12), Ui.dp(4));
        stripWrap.addView(targetHintTv);
        root.addView(stripWrap);

        // 群聊消息区
        chatScroll = new ScrollView(this);
        chatScroll.setVerticalScrollBarEnabled(false);
        chatScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        chatBox = Ui.vbox(this);
        chatBox.setPadding(Ui.dp(12), Ui.dp(6), Ui.dp(12), Ui.dp(14));
        chatScroll.addView(chatBox);
        root.addView(chatScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 底部快捷催促 + 输入区
        LinearLayout bottom = Ui.vbox(this);
        bottom.setBackgroundColor(Ui.CARD);
        bottom.setElevation(Ui.dp(10));

        typingBar = Ui.hbox(this);
        typingBar.setPadding(Ui.dp(14), Ui.dp(4), Ui.dp(14), Ui.dp(0));
        TextView tl = Ui.tv(this, "群里有 AI 正在打字发言", 11, Ui.SUB, false);
        FxViews.TypingDotsView dots = new FxViews.TypingDotsView(this);
        typingBar.addView(tl);
        typingBar.addView(dots, new LinearLayout.LayoutParams(Ui.dp(30), Ui.dp(20)));
        typingBar.setVisibility(View.GONE);
        bottom.addView(typingBar);

        HorizontalScrollView qhs = new HorizontalScrollView(this);
        qhs.setHorizontalScrollBarEnabled(false);
        quickRow = Ui.hbox(this);
        quickRow.setPadding(Ui.dp(10), Ui.dp(8), Ui.dp(10), Ui.dp(2));
        qhs.addView(quickRow);
        bottom.addView(qhs);

        LinearLayout inputRow = Ui.hbox(this);
        inputRow.setPadding(Ui.dp(10), Ui.dp(6), Ui.dp(10), Ui.dp(10));
        inputEt = Ui.area(this, "在群里说点什么，催他们快点也行…", 13.5f, 1);
        inputEt.setMaxLines(3);
        inputEt.setGravity(Gravity.CENTER_VERTICAL);
        inputEt.setPadding(Ui.dp(12), Ui.dp(9), Ui.dp(12), Ui.dp(9));
        LinearLayout.LayoutParams elp = Ui.lpw1();
        elp.setMargins(0, 0, Ui.dp(8), 0);
        inputRow.addView(inputEt, elp);

        TextView sendBtn = Ui.gradBtn(this, "发送");
        sendBtn.setTextSize(14f);
        sendBtn.setPadding(Ui.dp(16), Ui.dp(9), Ui.dp(16), Ui.dp(9));
        sendBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String t = inputEt.getText().toString().trim();
                if (t.isEmpty()) return;
                inputEt.setText("");
                sendUser(t, false, null);
            }
        });
        inputRow.addView(sendBtn);
        bottom.addView(inputRow);
        root.addView(bottom);

        buildQuickChips();
        setContentView(root);

        renderAll();
        refreshMemberStrip();
        refreshBusyUi();

        if (engine.projectId.isEmpty()) {
            root.postDelayed(new Runnable() { @Override public void run() { openStartDialog(); } }, 260);
        }
    }

    private void applyBars() {
        Window w = getWindow();
        w.setStatusBarColor(Ui.BG);
        w.setNavigationBarColor(Ui.NAV_BG);
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE;
        if (!Ui.DARK) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (android.os.Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        w.getDecorView().setSystemUiVisibility(flags);
    }

    @Override
    protected void onResume() {
        super.onResume();
        engine.listener = this;
        renderAll();
        refreshMemberStrip();
        refreshBusyUi();
    }

    @Override
    public void onBackPressed() {
        if (engine.isRunning()) {
            new AlertDialog.Builder(this)
                    .setTitle("会议还在群里进行中")
                    .setMessage("返回后 AI 仍在后台讨论和写文件，随时可以点「进入会议」回来继续看。")
                    .setPositiveButton("后台继续", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int w) { finish(); }
                    })
                    .setNegativeButton("停止讨论并退出", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int w) { engine.abort(); finish(); }
                    })
                    .show();
        } else {
            finish();
        }
    }

    // ================= 快捷催促按钮 =================

    private void buildQuickChips() {
        quickRow.removeAllViews();
        String[][] defs = {
                {"⚡ 催进度", "快点，别绕弯子了！直接说现在的成果和结论，或者马上开始干！"},
                {"📦 马上做 APK", "别聊了，现在直接把原生 APK 完整源码写出来，马上打包给我安装！"},
                {"📄 写出文件", "把刚才讨论确定的内容现在写成正式文件交付，用 @@file 格式输出完整文件。"},
                {"🎯 直接给结论", "不要展开分析，直接给最终结论和下一步怎么做（100字内）。"},
                {"🔍 自查一下", "检查一下当前方案和代码有没有明显漏洞或没做完的地方，直接指出并补上。"}
        };
        for (final String[] d : defs) {
            TextView chip = Ui.tv(this, d[0], 12, Ui.ACCENT, true);
            chip.setPadding(Ui.dp(11), Ui.dp(7), Ui.dp(11), Ui.dp(7));
            chip.setBackground(Ui.rippleStroke(Ui.BTN_GHOST_BG, 14, Ui.BTN_GHOST_LINE, Ui.alpha(Ui.ACCENT, 50)));
            Ui.bouncy(chip);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (engine.groupMembers().isEmpty()) { actToast("先点右上角「拉人」把模型拉进群"); return; }
                    String label = d[0].substring(2);
                    if (label.startsWith("马上做")) {
                        autoScroll = true;
                        engine.userSend(d[1], targetSelection(), MeetingEngine.apkDirectiveText(), true, false);
                    } else if (label.startsWith("写出文件")) {
                        String dir = "【强制文件交付任务】请立刻用 @@file: 路径\\n完整内容\\n@@end 格式输出至少 1~3 个完整文件（不要写空泛方案，要具体可用的文档或代码），前后加一两句群聊口吻的话即可。特别要求：" + d[1];
                        engine.userSend(d[1], targetSelection(), dir, false, false);
                    } else {
                        sendUser(d[1], true, null);
                    }
                    Ui.popBounce(chip);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, Ui.dp(7), 0);
            quickRow.addView(chip, lp);
        }

        TextView matChip = Ui.tv(this, "🌐 搜素材", 12, 0xFF8B5CF6, true);
        matChip.setPadding(Ui.dp(11), Ui.dp(7), Ui.dp(11), Ui.dp(7));
        matChip.setBackground(Ui.rippleStroke(Ui.BTN_GHOST_BG, 14, Ui.BTN_GHOST_LINE, Ui.alpha(0xFF8B5CF6, 60)));
        Ui.bouncy(matChip);
        matChip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(MeetingActivity.this, MaterialSearchActivity.class).putExtra("from_meeting", true));
            }
        });
        LinearLayout.LayoutParams mclp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mclp.setMargins(0, 0, Ui.dp(7), 0);
        quickRow.addView(matChip, mclp);

        stopBtn = Ui.tv(this, "■ 打断", 12, Color.WHITE, true);
        stopBtn.setPadding(Ui.dp(12), Ui.dp(7), Ui.dp(12), Ui.dp(7));
        stopBtn.setBackground(Ui.ripple(0xFFDC2626, 14, 0x40FFFFFF));
        Ui.bouncy(stopBtn);
        stopBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { engine.abort(); actToast("已打断当前发言"); } });
        quickRow.addView(stopBtn);
    }

    private List<String> targetSelection() {
        if (mentionAll) return new ArrayList<String>(Arrays.asList("ALL"));
        if (!mentionKeys.isEmpty()) return new ArrayList<String>(mentionKeys);
        return null; // null -> 默认叫主持人
    }

    private void sendUser(String text, boolean forceModel, String directive) {
        if (engine.groupMembers().isEmpty()) {
            actToast("先点右上角「拉人」把模型拉进群");
            return;
        }
        autoScroll = true;
        engine.userSend(text, targetSelection(), directive, false, false);
    }

    private void actToast(String s) { android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show(); }

    // ================= 拉人 / 新会议 弹窗 =================

    private void openStartDialog() {
        showModelPickerDialog(true);
    }

    private void openPullDialog() {
        if (engine.projectId.isEmpty()) { openStartDialog(); return; }
        showModelPickerDialog(false);
    }

    /** 自定义勾选弹窗：绝不与多选列表重叠，布局稳定。 */
    private void showModelPickerDialog(final boolean freshStart) {
        final List<Member> avail = availableAll();
        if (avail.isEmpty()) {
            actToast("还没有可用模型：请先到「模型与设置」配置 Key、自定义模型或添加电脑");
            return;
        }
        final boolean[] checked = new boolean[avail.size()];
        final Set<String> cur = new HashSet<String>();
        for (Member g : engine.groupMembers()) cur.add(g.key);
        for (int i = 0; i < avail.size(); i++) {
            if (freshStart) checked[i] = cur.isEmpty() ? i < Math.min(4, avail.size()) : cur.contains(avail.get(i).key);
            else checked[i] = cur.contains(avail.get(i).key);
        }

        final android.app.Dialog d = new android.app.Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout rootBox = Ui.vbox(this);
        rootBox.setBackground(Ui.round(Ui.CARD, 22));
        rootBox.setPadding(Ui.dp(16), Ui.dp(14), Ui.dp(16), Ui.dp(14));

        LinearLayout head = Ui.hbox(this);
        TextView title = Ui.tv(this, freshStart ? "拉起群聊 · 点击模型拉进群" : "拉人 / 移人（勾选谁就在群里）", 16, Ui.TEXT, true);
        title.setLayoutParams(Ui.lpw1());
        TextView close = Ui.tv(this, "✕", 16, Ui.SUB, false);
        close.setPadding(Ui.dp(8), Ui.dp(2), Ui.dp(2), Ui.dp(6));
        close.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { d.dismiss(); } });
        head.addView(title); head.addView(close);
        rootBox.addView(head);

        final EditText topicEt;
        if (freshStart) {
            topicEt = Ui.area(this, "开会主题/需求（可留空，进群后再直接说）", 13f, 2);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tlp.setMargins(0, Ui.dp(10), 0, Ui.dp(6));
            rootBox.addView(topicEt, tlp);
        } else {
            topicEt = null;
            TextView tip = Ui.tv(this, "勾选中的模型会在群里；取消勾选会被移出群聊。", 11.5f, Ui.MUTED, false);
            tip.setPadding(0, Ui.dp(6), 0, 0);
            rootBox.addView(tip);
        }

        final ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        final LinearLayout listBox = Ui.vbox(this);
        sv.addView(listBox);
        LinearLayout.LayoutParams svlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        svlp.setMargins(0, Ui.dp(6), 0, Ui.dp(10));
        rootBox.addView(sv, svlp);

        for (int i = 0; i < avail.size(); i++) {
            final int idx = i;
            final Member m = avail.get(i);
            LinearLayout row = Ui.hbox(this);
            row.setBackground(Ui.round(Ui.CARD2, 13));
            row.setPadding(Ui.dp(10), Ui.dp(7), Ui.dp(10), Ui.dp(7));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.setMargins(0, 0, 0, Ui.dp(6));
            row.setLayoutParams(rlp);

            final android.widget.CheckBox cb = new android.widget.CheckBox(this);
            cb.setChecked(checked[i]);
            cb.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
                @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) { checked[idx] = on; }
            });
            row.addView(cb);

            LinearLayout names = Ui.vbox(this);
            names.setPadding(Ui.dp(6), 0, 0, 0);
            names.setLayoutParams(Ui.lpw1());
            names.addView(Ui.tv(this, m.name, 14, Ui.TEXT, true));
            TextView modelTv = Ui.tv(this, m.model + " · " + ("openai".equals(m.protocol) ? "OpenAI兼容" : "Claude协议"), 11, Ui.MUTED, false);
            modelTv.setSingleLine(true); modelTv.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            names.addView(modelTv);
            row.addView(names);

            // 整行点击切换勾选，点起来特别顺手
            row.setClickable(true);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    cb.setChecked(!cb.isChecked());
                    Ui.popBounce(v);
                }
            });
            listBox.addView(row);
        }

        LinearLayout btns = Ui.hbox(this);
        TextView okBtn = Ui.gradBtn(this, freshStart ? "拉进群聊" : "确定更新群成员");
        okBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        okBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                List<Member> picked = new ArrayList<Member>();
                List<String> keys = new ArrayList<String>();
                for (int i = 0; i < avail.size(); i++) {
                    if (checked[i]) { picked.add(avail.get(i)); keys.add(avail.get(i).key); }
                }
                if (freshStart) {
                    if (picked.isEmpty()) { actToast("至少选一个模型拉进群"); return; }
                    mentionKeys.clear(); mentionAll = false; autoScroll = true;
                    engine.startMeeting(topicEt.getText().toString().trim(), picked, picked.get(0).key);
                    d.dismiss();
                    renderAll(); refreshMemberStrip(); refreshBusyUi();
                } else {
                    engine.syncMembers(keys);
                    d.dismiss();
                    refreshMemberStrip(); autoScroll = true;
                }
            }
        });
        btns.addView(okBtn);
        rootBox.addView(btns);

        d.setContentView(rootBox);
        d.show();
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, (int) (getResources().getDisplayMetrics().heightPixels * 0.85f));
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
    }

    private List<Member> availableAll() {
        List<Member> out = new ArrayList<Member>();
        Set<String> seen = new HashSet<String>();
        for (Member m : engine.cfg.availableMembers()) if (seen.add(m.key)) out.add(m);
        // 也合并静态共享配置里的成员（防止设置页刚改的没刷新）
        Config mainCfg = MainActivity.getSharedConfig(engine.cfg);
        if (mainCfg != engine.cfg) {
            engine.cfg = mainCfg;
            out.clear(); seen.clear();
            for (Member m : mainCfg.availableMembers()) if (seen.add(m.key)) out.add(m);
        }
        return out;
    }

    // ================= 成员点名横条 =================

    private void refreshMemberStrip() {
        List<Member> group = engine.groupMembers();
        int n = group.size();
        titleTv.setText(n > 0 ? ("AI 会议群（" + n + " 人）") : "AI 会议群聊");
        subTv.setText(n > 0 ? ("群主是你 · 点上方头像点名，或直接开催") : "像微信群一样把模型拉进来讨论");
        memberStrip.removeAllViews();
        if (n == 0) {
            TextView go = Ui.pillBtn(this, "＋ 点这里拉模型进群", Ui.ACCENT);
            go.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openPullDialog(); } });
            memberStrip.addView(go);
            targetHintTv.setText("群里还没有人 · 点击上方「拉人」勾选模型");
            return;
        }

        final TextView allChip = memberChipView("全员", null, mentionAll, true);
        allChip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { mentionAll = true; mentionKeys.clear(); refreshMemberStrip(); }
        });
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.setMargins(0, 0, Ui.dp(7), 0);
        memberStrip.addView(allChip, alp);

        for (final Member m : group) {
            boolean sel = !mentionAll && mentionKeys.contains(m.key);
            final String shortNm = m.name.length() > 8 ? m.name.substring(0, 8) : m.name;
            TextView chip = memberChipView(shortNm, m.color, sel, false);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    mentionAll = false;
                    if (mentionKeys.contains(m.key)) mentionKeys.remove(m.key);
                    else mentionKeys.add(m.key);
                    Ui.popBounce(v);
                    refreshMemberStrip();
                }
            });
            chip.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    openMemberOptions(m);
                    return true;
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, Ui.dp(7), 0);
            memberStrip.addView(chip, lp);
        }
        updateTargetHint();
    }

    private TextView memberChipView(String label, String colorHex, boolean selected, boolean isAll) {
        String prefix = isAll ? "◎ " : "● ";
        TextView t = Ui.tv(this, prefix + label, 12, selected ? Color.WHITE : Ui.TEXT, selected);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.dp(10), Ui.dp(7), Ui.dp(10), Ui.dp(7));
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        if (selected) {
            t.setBackground(Ui.gradRipple(Ui.BTN_C1, Ui.BTN_C2, 14));
        } else {
            t.setBackground(Ui.rippleStroke(Ui.CARD, 14, Ui.LINE, Ui.alpha(Ui.ACCENT, 40)));
        }
        Ui.bouncy(t, 0.92f);
        return t;
    }

    private void updateTargetHint() {
        if (mentionAll) {
            targetHintTv.setText("当前呼叫：全体成员一起回（长按群友头像可设为/取消主持人）");
        } else if (!mentionKeys.isEmpty()) {
            List<String> ns = new ArrayList<String>();
            for (Member m : engine.groupMembers()) if (mentionKeys.contains(m.key)) ns.add(m.name);
            targetHintTv.setText("当前点名呼叫：" + android.text.TextUtils.join("、", ns) + "（点「全员」可叫所有人）");
        } else {
            targetHintTv.setText("默认呼叫：主持人「" + engine.hostName() + "」（点头像点名谁回，长按头像换人当主持）");
        }
    }

    private void openMemberOptions(final Member m) {
        String[] opts = {m.key.equals(engine.hostKey) ? "取消主持人（自动转第一位）" : "设为群主持人（默认被呼叫）", "移出群聊"};
        new AlertDialog.Builder(this)
                .setTitle(m.name + "（" + m.shortModel() + "）")
                .setItems(opts, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            if (!m.key.equals(engine.hostKey)) { engine.setHost(m.key); actToast("已将「" + m.name + "」设为主持人"); }
                            else actToast("它已经是主持人了");
                        } else if (which == 1) {
                            List<String> remain = new ArrayList<String>();
                            for (Member g : engine.groupMembers()) if (!g.key.equals(m.key)) remain.add(g.key);
                            engine.syncMembers(remain);
                            refreshMemberStrip();
                        }
                        refreshMemberStrip();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ================= 消息渲染 =================

    private void renderAll() {
        chatBox.removeAllViews();
        vhMap.clear();
        List<MeetingEngine.ChatMsg> snap = new ArrayList<MeetingEngine.ChatMsg>();
        synchronized (engine.lock) { snap.addAll(engine.items); }
        if (engine.projectId.isEmpty() || snap.isEmpty()) {
            showWelcomeCard();
            return;
        }
        for (MeetingEngine.ChatMsg m : snap) appendMsgView(m, false);
        if (autoScroll) scrollBottom();
    }

    private void showWelcomeCard() {
        LinearLayout card = Ui.card(this);
        card.setPadding(Ui.dp(18), Ui.dp(18), Ui.dp(18), Ui.dp(18));
        TextView t = Ui.tv(this, "👋 欢迎来到会议群聊", 18, Ui.TEXT, true);
        TextView p = Ui.tv(this, "1. 点右上角「拉人」或下面按钮，勾选你需要的模型拉进群。\n2. 像微信群一样直接在底部发话、插话、催进度（试试「快点，直接给结论」）。\n3. 点「马上做 APK」：AI 在群里写好原生代码，手机本地直接编译出可安装的 APK。", 13, Ui.SUB, false);
        p.setLineSpacing(Ui.dp(5), 1f);
        p.setPadding(0, Ui.dp(10), 0, Ui.dp(14));
        TextView go = Ui.gradBtn(this, "＋ 拉模型进群开会");
        go.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openPullDialog(); } });
        card.addView(t); card.addView(p); card.addView(go);
        chatBox.addView(card);
        Ui.popIn(card, 0);
    }

    private void appendMsgView(MeetingEngine.ChatMsg m, boolean animate) {
        ViewHolder vh = buildViewFor(m);
        vhMap.put(m, vh);
        chatBox.addView(vh.root);
        bindView(vh, m);
        if (animate) Ui.popIn(vh.root, 0);
    }

    private ViewHolder buildViewFor(MeetingEngine.ChatMsg m) {
        ViewHolder vh = new ViewHolder();
        if ("system".equals(m.type)) {
            TextView t = Ui.tv(this, m.text, 11, Ui.MUTED, false);
            t.setGravity(Gravity.CENTER);
            t.setPadding(Ui.dp(12), Ui.dp(6), Ui.dp(12), Ui.dp(6));
            t.setBackground(Ui.round(Ui.CARD2, 12));
            LinearLayout wrap = new LinearLayout(this);
            wrap.setGravity(Gravity.CENTER);
            wrap.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            wlp.setMargins(0, Ui.dp(6), 0, Ui.dp(6));
            wrap.setLayoutParams(wlp);
            vh.root = wrap;
            vh.body = t;
            return vh;
        }

        LinearLayout row = Ui.hbox(this);
        row.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.setMargins(0, Ui.dp(8), 0, Ui.dp(2));
        row.setLayoutParams(rlp);

        if ("user".equals(m.type)) {
            View sp = new View(this);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, 1, 0.25f);
            row.addView(sp, slp);

            LinearLayout b = Ui.vbox(this);
            b.setBackground(tailBubble(Ui.BTN_P_C1, true));
            b.setPadding(Ui.dp(13), Ui.dp(9), Ui.dp(13), Ui.dp(10));
            TextView body = Ui.tv(this, m.text, 14.5f, Color.WHITE, false);
            body.setMaxWidth(Ui.dp(260));
            body.setTextIsSelectable(true);
            b.addView(body);
            row.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            vh.root = row; vh.body = body;
            return vh;
        }

        // 左侧头像 + 内容列
        String init = (m.name != null && !m.name.isEmpty()) ? m.name.substring(0, 1) : "AI";
        if ("model".equals(m.type)) {
            init = m.model != null && !m.model.isEmpty() ? m.model.substring(0, 1).toUpperCase() : (m.name != null && !m.name.isEmpty() ? m.name.substring(0, 1) : "AI");
        }
        TextView av = Ui.tv(this, init, 15, Color.WHITE, true);
        av.setGravity(Gravity.CENTER);
        try {
            int c = Color.parseColor(m.color);
            av.setBackground(Ui.round(c, 12));
        } catch (Exception e) { av.setBackground(Ui.round(0xFF06B6D4, 12)); }
        LinearLayout.LayoutParams avlp = new LinearLayout.LayoutParams(Ui.dp(36), Ui.dp(36));
        avlp.setMargins(0, Ui.dp(2), Ui.dp(8), 0);
        row.addView(av, avlp);

        LinearLayout col = Ui.vbox(this);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.78f));
        LinearLayout headRow = Ui.hbox(this);
        TextView title = Ui.tv(this, m.name == null ? "" : m.name, 12, Ui.SUB, true);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setMaxWidth(Ui.dp(170));
        headRow.addView(title);
        TextView status = Ui.tv(this, "", 11, Ui.ACCENT, false);
        status.setPadding(Ui.dp(8), 0, 0, 0);
        headRow.addView(status);
        col.addView(headRow);

        LinearLayout bubbleBox = Ui.vbox(this);
        bubbleBox.setPadding(Ui.dp(12), Ui.dp(9), Ui.dp(12), Ui.dp(10));
        bubbleBox.setBackground(tailBubble(Ui.CARD, false));

        TextView body = Ui.tv(this, m.text == null ? "" : m.text, 14, Ui.TEXT, false);
        body.setMaxWidth(Ui.dp(262));
        body.setTextIsSelectable(true);
        bubbleBox.addView(body);

        TextView sub = Ui.tv(this, "", 11.5f, Ui.MUTED, false);
        sub.setPadding(0, Ui.dp(6), 0, 0);
        sub.setVisibility(View.GONE);
        bubbleBox.addView(sub);

        LinearLayout btnRow = Ui.hbox(this);
        btnRow.setPadding(0, Ui.dp(10), 0, 0);
        btnRow.setVisibility(View.GONE);
        bubbleBox.addView(btnRow);

        LinearLayout.LayoutParams bblp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bblp.setMargins(0, Ui.dp(4), 0, 0);
        col.addView(bubbleBox, bblp);
        row.addView(col);

        vh.root = row; vh.body = body; vh.sub = sub; vh.status = status;
        vh.title = title; vh.btnRow = btnRow;
        return vh;
    }

    private GradientDrawable tailBubble(int color, boolean isUser) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(color);
        float big = Ui.dp(15), small = Ui.dp(4);
        if (isUser) g.setCornerRadii(new float[]{big, big, small, small, big, big, big, big});
        else {
            g.setCornerRadii(new float[]{small, small, big, big, big, big, big, big});
            g.setStroke(Ui.dp(1), Ui.LINE);
        }
        return g;
    }

    private void bindView(ViewHolder vh, final MeetingEngine.ChatMsg m) {
        if (vh.body == null) return;
        if ("system".equals(m.type)) { vh.body.setText(m.text); return; }
        if ("user".equals(m.type)) { vh.body.setText(m.text); return; }

        if (vh.status != null) {
            if ("model".equals(m.type)) {
                if (m.streaming) {
                    vh.status.setText("发言中…");
                    vh.status.setTextColor(Ui.ACCENT);
                    Ui.pulse(vh.status, true);
                } else {
                    Ui.pulse(vh.status, false);
                    vh.status.setText(m.error ? "发送失败" : "");
                }
            } else vh.status.setText("");
        }

        vh.body.setText(m.text == null ? "" : m.text);
        vh.body.setTextColor(m.error ? Ui.RED : (m.type.equals("model") ? Ui.TEXT : Ui.TEXT));

        if (vh.sub != null) {
            if (m.sub != null && !m.sub.isEmpty() && !"model".equals(m.type)) {
                vh.sub.setVisibility(View.VISIBLE);
                vh.sub.setText(m.sub);
            } else vh.sub.setVisibility(View.GONE);
        }

        if (vh.btnRow != null) {
            vh.btnRow.removeAllViews();
            vh.btnRow.setVisibility(View.GONE);
            if ("files".equals(m.type)) {
                vh.btnRow.setVisibility(View.VISIBLE);
                vh.btn1 = Ui.primaryBtn(this, "查看 / 导出这些文件");
                vh.btn1.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { openProjectFiles(m.projectId); }
                });
                vh.btnRow.addView(vh.btn1);
            } else if ("apk".equals(m.type) && "ok".equals(m.statusKey) && m.path != null && !m.path.isEmpty()) {
                vh.btnRow.setVisibility(View.VISIBLE);
                vh.btn1 = Ui.gradBtn(this, "⬇ 安装 APK");
                vh.btn1.setTextSize(13.5f);
                vh.btn1.setPadding(Ui.dp(14), Ui.dp(8), Ui.dp(14), Ui.dp(8));
                vh.btn1.setBackground(Ui.gradRipple(0xFF059669, 0xFF10B981, 14));
                final String rel = m.path;
                vh.btn1.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        Intent it = new Intent(MeetingActivity.this, MainActivity.class);
                        it.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
                        it.putExtra("install_pid", m.projectId);
                        it.putExtra("install_rel", rel);
                        startActivity(it);
                    }
                });
                TextView openDir = Ui.ghostBtn(this, "查看 APK 目录");
                openDir.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { openProjectFiles(m.projectId); }
                });
                LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                b1.setMargins(0, 0, Ui.dp(8), 0);
                vh.btnRow.addView(vh.btn1, b1);
                vh.btnRow.addView(openDir);
            }
        }
    }

    private void openProjectFiles() { openProjectFiles(engine.projectId); }
    private void openProjectFiles(String pid) {
        if (pid == null || pid.isEmpty()) { actToast("项目还没创建"); return; }
        Intent it = new Intent(this, MainActivity.class);
        it.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        it.putExtra("open_pid", pid);
        startActivity(it);
    }

    private void scrollBottom() {
        chatScroll.post(new Runnable() {
            @Override public void run() { chatScroll.fullScroll(View.FOCUS_DOWN); }
        });
    }

    // ================= MeetingEngine.Listener（主线程回调） =================

    private void maybeCelebrate(MeetingEngine.ChatMsg m) {
        if ("apk".equals(m.type) && "ok".equals(m.statusKey) && !celebratedApks.contains(m)) {
            celebratedApks.add(m);
            FxViews.burst(this);
        }
    }

    @Override public void onMsgAdded(MeetingEngine.ChatMsg m) {
        maybeCelebrate(m);
        if (vhMap.isEmpty() && chatBox.getChildCount() > 0) {
            chatBox.removeAllViews();
        }
        appendMsgView(m, true);
        refreshBusyUi();
        if (autoScroll || "user".equals(m.type)) { autoScroll = true; scrollBottom(); }
    }

    @Override public void onMsgUpdated(MeetingEngine.ChatMsg m) {
        maybeCelebrate(m);
        ViewHolder vh = vhMap.get(m);
        if (vh != null) {
            bindView(vh, m);
            if (autoScroll && ("model".equals(m.type) || "apk".equals(m.type))) scrollBottom();
        }
        refreshBusyUi();
    }

    @Override public void onGroupChanged() {
        refreshMemberStrip();
    }

    @Override public void onBusyChanged() {
        refreshBusyUi();
        refreshMemberStripSub();
    }

    private void refreshMemberStripSub() {
        if (engine.isRunning()) subTv.setText("AI 正在群里发言…（你可以随时发话插队催进度）");
        else subTv.setText("群主是你 · 点上方头像点名，或直接开催");
    }

    private void refreshBusyUi() {
        if (stopBtn != null) stopBtn.setVisibility(engine.isRunning() ? View.VISIBLE : View.GONE);
        if (typingBar != null) typingBar.setVisibility(engine.isRunning() ? View.VISIBLE : View.GONE);
        refreshMemberStripSub();
    }
}
