package com.aicouncil.hall;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.text.InputType;
import android.text.method.PasswordTransformationMethod;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 设置页：自定义模型（独立入口，完整参数）+ 预置服务商配置 + 主持人 + 生成参数。 */
public class SettingsScreen extends Screen {

    private ScrollView scroll;
    private LinearLayout content;

    public SettingsScreen(MainActivity a) {
        super(a);

        LinearLayout header = Ui.vbox(a);
        header.setPadding(Ui.dp(18), Ui.dp(12), Ui.dp(18), Ui.dp(6));
        header.addView(Ui.tv(a, "设置", 21, Ui.TEXT, true));
        TextView sub = Ui.tv(a, "填入 API Key 或添加同一 Wi-Fi 下的电脑 · 请求直连模型接口", 11, Ui.MUTED, false);
        header.addView(sub);
        root.addView(header);

        scroll = new ScrollView(a);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        content = Ui.vbox(a);
        content.setPadding(Ui.dp(14), Ui.dp(4), Ui.dp(14), Ui.dp(28));
        scroll.addView(content, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
    }

    @Override
    public void onShow() {
        render();
    }

    private LinearLayout sectionCard(String title, String sub) {
        LinearLayout card = Ui.card(act);
        card.setBackground(Ui.round(Ui.CARD, 20));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(12), 0, 0);
        card.setLayoutParams(lp);
        card.addView(Ui.tv(act, title, 15, Ui.TEXT, true));
        if (sub != null && !sub.isEmpty()) {
            TextView s = Ui.tv(act, sub, 11, Ui.MUTED, false);
            s.setPadding(0, Ui.dp(3), 0, 0);
            card.addView(s);
        }
        content.addView(card);
        return card;
    }

    // ======================= 页面主体 =======================

    private void render() {
        content.removeAllViews();
        buildThemeSection();
        ComputerUi.renderSection(act, content, new Runnable() {
            @Override public void run() { render(); }
        });
        buildCustomSection();
        buildPluginSection();
        buildProvidersSection();
        buildHostSection();
        buildParamsSection();
        buildAboutSection();
        Ui.staggerIn(content);
    }

    // ----------------------- 外观与主题 -----------------------
    private void buildThemeSection() {
        LinearLayout card = sectionCard("外观与灵动配色", "颜色跟随系统深浅模式" + (android.os.Build.VERSION.SDK_INT >= 31 ? "，Android 12+ 支持 Material You 系统壁纸取色" : "，Android 12+ 设备可开启系统动态取色"));
        final android.content.SharedPreferences sp = act.getSharedPreferences("ui_theme_prefs", 0);
        final int curMode = sp.getInt("mode", 0);

        LinearLayout modeRow = Ui.hbox(act);
        String[] labels = {"跟随系统", "深色模式", "浅色模式"};
        for (int i = 0; i < 3; i++) {
            final int m = i;
            boolean sel = curMode == i;
            TextView b = Ui.tv(act, labels[i], 12, sel ? Color.WHITE : Ui.TEXT, sel);
            b.setGravity(Gravity.CENTER);
            b.setPadding(Ui.dp(6), Ui.dp(9), Ui.dp(6), Ui.dp(9));
            b.setBackground(sel ? Ui.gradRipple(Ui.BTN_C1, Ui.BTN_C2, 15) : Ui.ripple(Ui.CARD2, 15, Ui.alpha(Ui.ACCENT, 40)));
            Ui.bouncy(b);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    sp.edit().putInt("mode", m).apply();
                    Ui.applyTheme(act);
                    act.recreate();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(i == 0 ? 0 : Ui.dp(6), Ui.dp(8), 0, 0);
            modeRow.addView(b, lp);
        }
        card.addView(modeRow);

        if (android.os.Build.VERSION.SDK_INT >= 31) {
            android.widget.Switch sw = new android.widget.Switch(act);
            sw.setText("Material You 壁纸动态取色（按键与主题色随系统壁纸变化）");
            sw.setTextColor(Ui.TEXT); sw.setTextSize(12.5f);
            sw.setChecked(sp.getBoolean("dynamic", false));
            sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
                @Override public void onCheckedChanged(android.widget.CompoundButton buttonView, boolean isChecked) {
                    sp.edit().putBoolean("dynamic", isChecked).apply();
                    if (isChecked) sp.edit().putInt("accent", 0).apply();
                    Ui.applyTheme(act);
                    act.recreate();
                }
            });
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            slp.setMargins(0, Ui.dp(12), 0, 0);
            card.addView(sw, slp);
        }

        TextView tip = Ui.tv(act, sp.getInt("accent", 0) == 0 && (sp.getBoolean("dynamic", true) || android.os.Build.VERSION.SDK_INT < 31) ? "当前按键色：品牌默认（石墨·磷光）" : "当前按键色：自定义强调色（点最左圆点恢复系统跟随）", 11, Ui.MUTED, false);
        tip.setPadding(0, Ui.dp(12), 0, Ui.dp(6));
        card.addView(tip);

        LinearLayout dots = Ui.hbox(act);
        // 第一个：自动/系统跟随
        TextView autoDot = Ui.tv(act, "A", 12, sp.getInt("accent", 0) == 0 ? Ui.ON_ACCENT : Ui.MUTED, true);
        autoDot.setGravity(Gravity.CENTER);
        autoDot.setBackground(Ui.round(sp.getInt("accent", 0) == 0 ? Ui.ACCENT : Ui.CARD2, 20, Ui.ACCENT, 1.5f));
        Ui.bouncy(autoDot, 0.85f);
        autoDot.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                sp.edit().putInt("accent", 0).apply();
                Ui.applyTheme(act); act.recreate();
            }
        });
        dots.addView(autoDot, new LinearLayout.LayoutParams(Ui.dp(36), Ui.dp(36)));
        for (final int col : Ui.ACCENT_PRESETS) {
            boolean sel = sp.getInt("accent", 0) == col;
            TextView d = Ui.tv(act, sel ? "✓" : "", 13, Color.WHITE, true);
            d.setGravity(Gravity.CENTER);
            d.setBackground(Ui.round(col, 20, Ui.TEXT, sel ? 2 : 0));
            Ui.bouncy(d, 0.85f);
            d.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    sp.edit().putInt("accent", col).apply();
                    Ui.applyTheme(act); act.recreate();
                }
            });
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Ui.dp(36), Ui.dp(36));
            dlp.setMargins(Ui.dp(9), 0, 0, 0);
            dots.addView(d, dlp);
        }
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dlp.setMargins(0, Ui.dp(2), 0, Ui.dp(4));
        card.addView(dots, dlp);
    }

    private void buildPluginSection() {
        PluginUi.renderSection(act, content, new Runnable() {
            @Override public void run() { render(); }
        });
    }

    // ----------------------- 自定义模型 -----------------------

    private void buildCustomSection() {
        LinearLayout card = sectionCard("自定义模型（重点功能）", "任何 OpenAI 兼容或 Anthropic 协议的接口都能接进来：中转站、自建网关、OpenRouter、Ollama、LM Studio、硅基流动私有部署等。");
        card.setBackground(Ui.round(Ui.CARD, 20, Ui.alpha(Ui.AMBER, 90), 1));

        List<JSONObject> list = act.config.customList();
        for (int i = 0; i < list.size(); i++) {
            card.addView(customRow(list.get(i)));
            if (i < list.size() - 1) card.addView(Ui.divider(act));
        }

        TextView addBtn = Ui.gradBtn(act, "＋ 添加自定义模型");
        addBtn.setBackground(Ui.gradRipple(0xFFD97706, 0xFFB45309, 14));
        addBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openCustomDialog(null); }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(12), 0, 0);
        card.addView(addBtn, lp);
    }

    private View customRow(final JSONObject c) {
        final String id = c.optString("id");
        LinearLayout box = Ui.vbox(act);
        box.setPadding(0, Ui.dp(10), 0, Ui.dp(10));

        LinearLayout top = Ui.hbox(act);
        LinearLayout col = Ui.vbox(act);
        col.setLayoutParams(Ui.lpw1());
        String protocol = "anthropic".equals(c.optString("protocol")) ? "Claude 协议" : "OpenAI 兼容";
        TextView title = Ui.tv(act, c.optString("name", "自定义模型") + "　[" + protocol + "]", 14, Ui.TEXT, true);
        TextView model = Ui.tv(act, "模型：" + c.optString("model", ""), 12, Ui.AMBER, false);
        model.setTypeface(Typeface.MONOSPACE);
        TextView ep = Ui.tv(act, c.optString("endpoint", ""), 11, Ui.MUTED, false);
        ep.setSingleLine(true);
        ep.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        col.addView(title);
        col.addView(model);
        col.addView(ep);
        top.addView(col);

        final TextView inChip = Ui.pillBtn(act, "", Ui.SUB);
        refreshInChip(inChip, act.config.isMember("custom:" + id));
        inChip.setPadding(Ui.dp(10), Ui.dp(6), Ui.dp(10), Ui.dp(6));
        inChip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String key = "custom:" + id;
                if (act.config.isMember(key)) act.config.removeMember(key);
                else act.config.addMember(key);
                refreshInChip(inChip, act.config.isMember(key));
            }
        });
        top.addView(inChip);
        box.addView(top);

        final TextView testResult = Ui.tv(act, "", 11, Ui.SUB, false);
        LinearLayout row = Ui.hbox(act);
        TextView testBtn = Ui.ghostBtn(act, "测试连接");
        testBtn.setPadding(Ui.dp(12), Ui.dp(6), Ui.dp(12), Ui.dp(6));
        testBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Member m = act.config.buildCustomMember(c);
                m.endpoint = Config.normalizeEndpoint(m.endpoint, m.protocol);
                TestRunner.run(act, m, testResult);
            }
        });
        TextView editBtn = Ui.ghostBtn(act, "编辑");
        editBtn.setPadding(Ui.dp(12), Ui.dp(6), Ui.dp(12), Ui.dp(6));
        editBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openCustomDialog(c); }
        });
        TextView delBtn = Ui.ghostBtn(act, "删除");
        delBtn.setTextColor(Ui.RED);
        delBtn.setPadding(Ui.dp(12), Ui.dp(6), Ui.dp(12), Ui.dp(6));
        delBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                act.config.removeCustom(id);
                act.toast("已删除自定义模型");
                render();
            }
        });
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p1.setMargins(0, 0, Ui.dp(8), 0);
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p2.setMargins(0, 0, Ui.dp(8), 0);
        row.setPadding(0, Ui.dp(8), 0, 0);
        row.addView(testBtn, p1);
        row.addView(editBtn, p2);
        row.addView(delBtn);
        box.addView(row);

        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.setMargins(0, Ui.dp(4), 0, 0);
        box.addView(testResult, rlp);
        return box;
    }

    private void refreshInChip(TextView tv, boolean in) {
        if (in) {
            tv.setText("已加入议员");
            tv.setTextColor(Ui.GREEN);
        } else {
            tv.setText("未加入议员");
            tv.setTextColor(Ui.MUTED);
        }
    }

    /** 自定义模型编辑弹窗（新增/编辑共用）。 */
    public void openCustomDialog(final JSONObject existing) {
        final Dialog d = new Dialog(act);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout box = Ui.vbox(act);
        box.setBackground(Ui.round(Ui.CARD, 20));
        box.setPadding(Ui.dp(16), Ui.dp(14), Ui.dp(16), Ui.dp(14));

        LinearLayout head = Ui.hbox(act);
        TextView title = Ui.tv(act, existing == null ? "添加自定义模型" : "编辑自定义模型", 16, Ui.TEXT, true);
        title.setLayoutParams(Ui.lpw1());
        TextView close = Ui.tv(act, "✕", 16, Ui.SUB, false);
        close.setPadding(Ui.dp(10), Ui.dp(2), Ui.dp(2), Ui.dp(6));
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        head.addView(title);
        head.addView(close);
        box.addView(head);

        final ScrollView formScroll = new ScrollView(act);
        LinearLayout form = Ui.vbox(act);
        formScroll.addView(form, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams fslp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        fslp.setMargins(0, Ui.dp(8), 0, Ui.dp(10));
        box.addView(formScroll, fslp);

        // 协议选择
        form.addView(fieldLabel("接口协议"));
        final String[] protocol = {existing != null && "anthropic".equals(existing.optString("protocol")) ? "anthropic" : "openai"};
        final TextView pOpenai = Ui.tv(act, "OpenAI 兼容 (/chat/completions)", 12, Ui.TEXT, true);
        final TextView pAnth = Ui.tv(act, "Anthropic (/messages)", 12, Ui.MUTED, true);
        pOpenai.setGravity(Gravity.CENTER);
        pAnth.setGravity(Gravity.CENTER);
        LinearLayout seg = Ui.hbox(act);
        seg.setBackground(Ui.round(Ui.FIELD, 12));
        seg.setPadding(Ui.dp(4), Ui.dp(4), Ui.dp(4), Ui.dp(4));
        LinearLayout.LayoutParams s1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f);
        LinearLayout.LayoutParams s2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        s2.setMargins(Ui.dp(4), 0, 0, 0);
        pOpenai.setPadding(0, Ui.dp(9), 0, Ui.dp(9));
        pAnth.setPadding(0, Ui.dp(9), 0, Ui.dp(9));
        seg.addView(pOpenai, s1);
        seg.addView(pAnth, s2);

        final Runnable refreshSeg = new Runnable() {
            @Override public void run() {
                boolean o = "openai".equals(protocol[0]);
                pOpenai.setBackground(Ui.round(o ? Ui.ACCENT : 0x00000000, 9));
                pOpenai.setTextColor(o ? Color.WHITE : Ui.MUTED);
                pAnth.setBackground(Ui.round(!o ? Ui.ACCENT : 0x00000000, 9));
                pAnth.setTextColor(!o ? Color.WHITE : Ui.MUTED);
            }
        };
        refreshSeg.run();
        pOpenai.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { protocol[0] = "openai"; refreshSeg.run(); }
        });
        pAnth.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { protocol[0] = "anthropic"; refreshSeg.run(); }
        });
        form.addView(seg, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        final EditText nameEt = formField(form, "显示名称（议员头像旁显示的名字）", existing != null ? existing.optString("name") : "", "例如：我的 GPT 中转站", false);
        final EditText urlEt = formField(form, "接口地址（填域名或 /v1 都可以，会自动补全）", existing != null ? existing.optString("endpoint") : "", "https://api.example.com/v1 或完整 /v1/chat/completions", false);

        // 常用接口模板快速填入
        LinearLayout tplRow = Ui.hbox(act);
        String[][] tpls = {
                {"OpenRouter", "https://openrouter.ai/api/v1/chat/completions"},
                {"Ollama 本地", "http://127.0.0.1:11434/v1/chat/completions"},
                {"通义兼容", "https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions"},
                {"自定义中转", "https://api.example.com/v1/chat/completions"}
        };
        HorizontalScrollViewSafe(form, tplRow, tpls, urlEt);

        final EditText modelEt = formField(form, "模型 ID（请求里的 model 字段）", existing != null ? existing.optString("model") : "", "例如 gpt-4o、deepseek-chat、claude-sonnet-4", false);
        final EditText keyEt = formField(form, "API Key（本地无鉴权服务可留空）", existing != null ? existing.optString("key") : "", "sk-...", true);
        TextView pullBtn = Ui.tv(act, "↻ 从接口自动拉取模型列表", 12, Ui.ACCENT, false);
        pullBtn.setPadding(0, Ui.dp(8), 0, 0);
        pullBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pullModelsInto(urlEt.getText().toString(), keyEt.getText().toString(), protocol[0], modelEt, false); }
        });
        form.addView(pullBtn);

        // Key 显示切换
        final TextView toggleKey = Ui.tv(act, "👁 显示 Key", 11, Ui.ACCENT, false);
        toggleKey.setGravity(Gravity.END);
        toggleKey.setPadding(0, Ui.dp(4), 0, Ui.dp(4));
        toggleKey.setOnClickListener(new View.OnClickListener() {
            boolean shown = false;
            @Override public void onClick(View v) {
                shown = !shown;
                keyEt.setTransformationMethod(shown ? null : new PasswordTransformationMethod());
                keyEt.setInputType(InputType.TYPE_CLASS_TEXT | (shown ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD : InputType.TYPE_TEXT_VARIATION_PASSWORD));
                keyEt.setSelection(keyEt.getText().length());
                toggleKey.setText(shown ? "🙈 隐藏 Key" : "👁 显示 Key");
            }
        });
        form.addView(toggleKey);

        final EditText headersEt = formField(form, "自定义请求头（可选，JSON 格式）", existing != null ? existing.optString("headers") : "", "{\"HTTP-Referer\":\"https://myapp.local\"}", false);
        headersEt.setSingleLine(false);

        final Switch joinSwitch = new Switch(act);
        joinSwitch.setText("加入议员列表（默认参与议事）");
        joinSwitch.setTextColor(Ui.TEXT);
        joinSwitch.setTextSize(13f);
        joinSwitch.setChecked(existing == null || act.config.isMember("custom:" + existing.optString("id")));
        LinearLayout.LayoutParams jlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        jlp.setMargins(0, Ui.dp(12), 0, Ui.dp(4));
        form.addView(joinSwitch, jlp);

        final TextView resultTv = Ui.tv(act, "", 12, Ui.SUB, false);
        resultTv.setPadding(0, Ui.dp(8), 0, 0);
        form.addView(resultTv);

        LinearLayout btnRow = Ui.hbox(act);
        TextView testBtn = Ui.ghostBtn(act, "测试连接");
        testBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Member m = readCustomForm(nameEt, urlEt, modelEt, keyEt, headersEt, protocol[0]);
                if (m == null) {
                    resultTv.setTextColor(Ui.RED);
                    resultTv.setText("请先填好接口地址和模型 ID");
                    return;
                }
                TestRunner.run(act, m, resultTv);
            }
        });
        TextView saveBtn = Ui.primaryBtn(act, "保存");
        saveBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Member m = readCustomForm(nameEt, urlEt, modelEt, keyEt, headersEt, protocol[0]);
                if (m == null) {
                    resultTv.setTextColor(Ui.RED);
                    resultTv.setText("接口地址和模型 ID 不能为空");
                    return;
                }
                try {
                    JSONObject o = new JSONObject();
                    String id = existing != null ? existing.optString("id") : "c" + System.currentTimeMillis();
                    o.put("id", id);
                    o.put("name", nameEt.getText().toString().trim().isEmpty() ? m.model : nameEt.getText().toString().trim());
                    o.put("protocol", protocol[0]);
                    o.put("endpoint", urlEt.getText().toString().trim());
                    o.put("model", modelEt.getText().toString().trim());
                    o.put("key", keyEt.getText().toString().trim());
                    o.put("headers", headersEt.getText().toString().trim());
                    act.config.upsertCustom(o);
                    String key = "custom:" + id;
                    if (joinSwitch.isChecked()) act.config.addMember(key);
                    else act.config.removeMember(key);
                    act.config.save();
                    act.toast("已保存自定义模型");
                    d.dismiss();
                    render();
                } catch (Exception e) {
                    resultTv.setTextColor(Ui.RED);
                    resultTv.setText("保存失败：" + e.getMessage());
                }
            }
        });
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        b2.setMargins(Ui.dp(10), 0, 0, 0);
        btnRow.addView(testBtn, b1);
        btnRow.addView(saveBtn, b2);
        box.addView(btnRow);

        d.setContentView(box);
        d.show();
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, (int) (act.getResources().getDisplayMetrics().heightPixels * 0.88f));
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
    }

    private void HorizontalScrollViewSafe(LinearLayout form, LinearLayout tplRow, String[][] tpls, final EditText urlEt) {
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(act);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        for (final String[] t : tpls) {
            TextView chip = Ui.tv(act, t[0], 11, Ui.ACCENT, false);
            chip.setPadding(Ui.dp(10), Ui.dp(5), Ui.dp(10), Ui.dp(5));
            chip.setBackground(Ui.rippleStroke(Ui.CARD2, 10, Ui.LINE, 0x33FFFFFF));
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    urlEt.setText(t[1]);
                    urlEt.setSelection(urlEt.getText().length());
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, Ui.dp(8), 0);
            tplRow.addView(chip, lp);
        }
        hs.addView(tplRow, new android.widget.HorizontalScrollView.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        form.addView(hs, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    private Member readCustomForm(EditText nameEt, EditText urlEt, EditText modelEt, EditText keyEt, EditText headersEt, String protocol) {
        String rawUrl = urlEt.getText().toString().trim();
        String model = modelEt.getText().toString().trim();
        if (rawUrl.isEmpty() || model.isEmpty()) return null;
        String headersStr = headersEt.getText().toString().trim();
        if (!headersStr.isEmpty()) {
            try { new JSONObject(headersStr); } catch (Exception e) {
                act.toast("自定义请求头不是合法 JSON");
                return null;
            }
        }
        Member m = new Member();
        m.name = nameEt.getText().toString().trim().isEmpty() ? model : nameEt.getText().toString().trim();
        m.protocol = protocol;
        m.endpoint = Config.normalizeEndpoint(rawUrl, protocol);
        m.model = model;
        m.apiKey = keyEt.getText().toString().trim();
        m.extraHeadersJson = headersStr;
        return m;
    }

    // ----------------------- 预置服务商 -----------------------

    private void buildProvidersSection() {
        LinearLayout card = sectionCard("模型服务商", "13 家预设接口地址与模型名已填好，你只需填 API Key；接口地址、模型列表都可以改。");

        for (final Presets.Preset p : Presets.LIST) {
            card.addView(Ui.divider(act));
            LinearLayout row = Ui.vbox(act);
            row.setPadding(0, Ui.dp(11), 0, Ui.dp(11));

            LinearLayout top = Ui.hbox(act);
            TextView badge = new TextView(act);
            badge.setText(p.mark);
            badge.setTextColor(Color.WHITE);
            badge.setTextSize(13f);
            badge.setTypeface(Typeface.DEFAULT_BOLD);
            badge.setGravity(Gravity.CENTER);
            badge.setBackground(Ui.round(p.color, 10));
            top.addView(badge, new LinearLayout.LayoutParams(Ui.dp(32), Ui.dp(32)));

            LinearLayout col = Ui.vbox(act);
            col.setLayoutParams(Ui.lpw1());
            col.setPadding(Ui.dp(10), 0, 0, 0);
            boolean ok = act.config.isProviderConfigured(p);
            TextView nameTv = Ui.tv(act, p.name + " · " + p.vendor, 14, Ui.TEXT, true);
            String modelsStr = act.config.modelsStrOf(p);
            int mCount = Config.splitModels(modelsStr).size();
            TextView stTv = Ui.tv(act, ok ? ("已配置 Key · " + mCount + " 个模型") : "未配置 Key" + (p.noKey ? "（本地可免 Key）" : ""), 11, ok ? Ui.GREEN : Ui.MUTED, false);
            col.addView(nameTv);
            col.addView(stTv);
            top.addView(col);

            TextView configBtn = Ui.pillBtn(act, "配置", Ui.ACCENT);
            configBtn.setPadding(Ui.dp(12), Ui.dp(6), Ui.dp(12), Ui.dp(6));
            configBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { openProviderDialog(p); }
            });
            top.addView(configBtn);
            row.addView(top);

            LinearLayout chipsRow = Ui.hbox(act);
            android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(act);
            hs.setHorizontalScrollBarEnabled(false);
            hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
            for (final String model : act.config.modelList(p)) {
                final String mKey = act.config.memberKey(p.id, model);
                final boolean in = act.config.isMember(mKey);
                TextView mc = Ui.tv(act, (in ? "✓ " : "＋ ") + MemberShort(model), 11, in ? Color.WHITE : Ui.MUTED, in);
                mc.setPadding(Ui.dp(10), Ui.dp(5), Ui.dp(10), Ui.dp(5));
                mc.setBackground(in
                        ? Ui.round(Ui.alpha(p.color, 180), 12)
                        : Ui.round(Ui.CARD2, 12, Ui.LINE, 1));
                mc.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (!ok && !act.config.isMember(mKey)) {
                            act.toast("请先点「配置」填入 API Key");
                            return;
                        }
                        if (act.config.isMember(mKey)) act.config.removeMember(mKey);
                        else act.config.addMember(mKey);
                        render();
                    }
                });
                LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                mlp.setMargins(0, 0, Ui.dp(6), 0);
                chipsRow.addView(mc, mlp);
            }
            LinearLayout.LayoutParams hslp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            hslp.setMargins(Ui.dp(40), Ui.dp(8), 0, 0);
            hs.addView(chipsRow, new android.widget.HorizontalScrollView.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            row.addView(hs, hslp);
            card.addView(row);
        }
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        PluginUi.handleActivityResult(act, requestCode, resultCode, data);
    }

    private void pullModelsInto(final String endpoint, final String key, final String protocol, final EditText target, final boolean multiSelect) {
        if (endpoint == null || endpoint.trim().isEmpty()) { act.toast("请先填写接口地址"); return; }
        act.toast("正在拉取模型列表…");
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final List<String> models = AiClient.fetchRemoteModels(endpoint.trim(), key.trim(), protocol, null);
                    act.ui.post(new Runnable() {
                        @Override public void run() {
                            try {
                                final String[] arr = models.toArray(new String[0]);
                                if (multiSelect) {
                                    final boolean[] checked = new boolean[arr.length];
                                    List<String> curList = Config.splitModels(target.getText().toString());
                                    for (int i = 0; i < arr.length; i++) checked[i] = curList.contains(arr[i]);
                                    new android.app.AlertDialog.Builder(act)
                                            .setTitle("勾选要启用的模型（可多选）")
                                            .setMultiChoiceItems(arr, checked, new android.content.DialogInterface.OnMultiChoiceClickListener() {
                                                @Override public void onClick(android.content.DialogInterface d, int which, boolean isChecked) { checked[which] = isChecked; }
                                            })
                                            .setPositiveButton("确定", new android.content.DialogInterface.OnClickListener() {
                                                @Override public void onClick(android.content.DialogInterface d, int w) {
                                                    List<String> merged = new ArrayList<String>(Config.splitModels(target.getText().toString()));
                                                    for (int i = 0; i < arr.length; i++) if (checked[i] && !merged.contains(arr[i])) merged.add(arr[i]);
                                                    target.setText(joinModels(merged.toArray(new String[0])));
                                                }
                                            })
                                            .setNegativeButton("取消", null)
                                            .show();
                                } else {
                                    new android.app.AlertDialog.Builder(act)
                                            .setTitle("选择要使用的模型（共 " + arr.length + " 个）")
                                            .setItems(arr, new android.content.DialogInterface.OnClickListener() {
                                                @Override public void onClick(android.content.DialogInterface d, int which) { target.setText(arr[which]); }
                                            }).show();
                                }
                            } catch (Exception e) {
                                act.toast("弹窗展示失败，请手动输入模型 ID");
                            }
                        }
                    });
                } catch (final Exception e) {
                    act.ui.post(new Runnable() {
                        @Override public void run() { act.toast("拉取失败：" + e.getMessage()); }
                    });
                }
            }
        }, "fetch-models").start();
    }

    private static String joinModels(String[] arr) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < arr.length; i++) { if (i > 0) sb.append(", "); sb.append(arr[i]); }
        return sb.toString();
    }

    private String MemberShort(String m) {
        int slash = m.lastIndexOf('/');
        if (slash >= 0 && slash < m.length() - 1) m = m.substring(slash + 1);
        return m.length() > 22 ? m.substring(0, 21) + "…" : m;
    }

    private void openProviderDialog(final Presets.Preset p) {
        final Dialog d = new Dialog(act);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout box = Ui.vbox(act);
        box.setBackground(Ui.round(Ui.CARD, 20));
        box.setPadding(Ui.dp(16), Ui.dp(14), Ui.dp(16), Ui.dp(14));

        LinearLayout head = Ui.hbox(act);
        TextView title = Ui.tv(act, p.name + " · 接口配置", 16, Ui.TEXT, true);
        title.setLayoutParams(Ui.lpw1());
        TextView close = Ui.tv(act, "✕", 16, Ui.SUB, false);
        close.setPadding(Ui.dp(10), Ui.dp(2), Ui.dp(2), Ui.dp(6));
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        head.addView(title);
        head.addView(close);
        box.addView(head);

        ScrollView fs = new ScrollView(act);
        LinearLayout form = Ui.vbox(act);
        fs.addView(form, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        flp.setMargins(0, Ui.dp(8), 0, Ui.dp(10));
        box.addView(fs, flp);

        TextView desc = Ui.tv(act, p.desc + "\n申请 Key：" + p.keyUrl, 11, Ui.MUTED, false);
        desc.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { act.openUrl(p.keyUrl); }
        });
        form.addView(desc);

        final EditText keyEt = formField(form, "API Key（" + p.keyHint + "）", act.config.keyOf(p), p.keyHint, true);
        final TextView toggleKey = Ui.tv(act, "👁 显示 Key", 11, Ui.ACCENT, false);
        toggleKey.setGravity(Gravity.END);
        toggleKey.setPadding(0, Ui.dp(4), 0, Ui.dp(4));
        toggleKey.setOnClickListener(new View.OnClickListener() {
            boolean shown = false;
            @Override public void onClick(View v) {
                shown = !shown;
                keyEt.setTransformationMethod(shown ? null : new PasswordTransformationMethod());
                keyEt.setSelection(keyEt.getText().length());
                toggleKey.setText(shown ? "🙈 隐藏 Key" : "👁 显示 Key");
            }
        });
        form.addView(toggleKey);

        final EditText urlEt = formField(form, "接口地址", act.config.endpointOf(p), p.endpoint, false);
        final EditText modelsEt = formField(form, "可用模型列表（用英文逗号分隔，第一个为默认模型）", act.config.modelsStrOf(p), p.models, false);
        modelsEt.setSingleLine(false);

        TextView pullBtn = Ui.tv(act, "↻ 从接口拉取最新模型列表填入", 12, Ui.ACCENT, false);
        pullBtn.setPadding(0, Ui.dp(8), 0, 0);
        pullBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String rawUrl = urlEt.getText().toString().trim();
                if (rawUrl.isEmpty()) { act.toast("先填接口地址"); return; }
                pullModelsInto(rawUrl, keyEt.getText().toString(), p.protocol, modelsEt, true);
            }
        });
        form.addView(pullBtn);
        TextView presetHint = Ui.tv(act, "点下面标签可直接添加模型：", 11, Ui.MUTED, false);
        presetHint.setPadding(0, Ui.dp(6), 0, 0);
        form.addView(presetHint);
        LinearLayout tagsRow = Ui.hbox(act);
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(act);
        hs.setHorizontalScrollBarEnabled(false);
        for (final String m : Config.splitModels(p.models)) {
            TextView tag = Ui.tv(act, "+ " + m, 11, Ui.ACCENT, false);
            tag.setPadding(Ui.dp(8), Ui.dp(4), Ui.dp(8), Ui.dp(4));
            tag.setBackground(Ui.round(Ui.CARD2, 8));
            tag.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    List<String> cur = Config.splitModels(modelsEt.getText().toString());
                    if (!cur.contains(m)) cur.add(m);
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < cur.size(); i++) { if (i > 0) sb.append(", "); sb.append(cur.get(i)); }
                    modelsEt.setText(sb.toString());
                }
            });
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            tlp.setMargins(0, 0, Ui.dp(6), 0);
            tagsRow.addView(tag, tlp);
        }
        hs.addView(tagsRow, new android.widget.HorizontalScrollView.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        form.addView(hs);

        final TextView resultTv = Ui.tv(act, "", 12, Ui.SUB, false);
        resultTv.setPadding(0, Ui.dp(8), 0, 0);
        form.addView(resultTv);

        LinearLayout btnRow = Ui.vbox(act);
        LinearLayout r1 = Ui.hbox(act);
        TextView testBtn = Ui.ghostBtn(act, "测试第一个模型");
        testBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                List<String> ms = Config.splitModels(modelsEt.getText().toString());
                if (ms.isEmpty()) { resultTv.setText("请填写模型名"); return; }
                String rawUrl = urlEt.getText().toString().trim();
                if (rawUrl.isEmpty()) { resultTv.setText("请填写接口地址"); return; }
                Member m = new Member();
                m.name = p.name;
                m.model = ms.get(0);
                m.protocol = p.protocol;
                m.endpoint = Config.normalizeEndpoint(rawUrl, p.protocol);
                m.apiKey = keyEt.getText().toString().trim();
                TestRunner.run(act, m, resultTv);
            }
        });
        TextView saveBtn = Ui.primaryBtn(act, "保存并加入议员");
        saveBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String key = keyEt.getText().toString().trim();
                if (key.isEmpty() && !p.noKey) {
                    resultTv.setTextColor(Ui.RED);
                    resultTv.setText("请先填写 API Key");
                    return;
                }
                String modelsText = modelsEt.getText().toString().trim();
                List<String> ms = Config.splitModels(modelsText);
                if (ms.isEmpty()) {
                    resultTv.setTextColor(Ui.RED);
                    resultTv.setText("请至少填写一个模型名");
                    return;
                }
                act.config.setProvider(p.id, key, urlEt.getText().toString().trim(), modelsText);
                // 默认把第一个模型加入议员
                act.config.addMember(act.config.memberKey(p.id, ms.get(0)));
                act.config.save();
                act.toast("已保存 " + p.name + "，已把 " + ms.get(0) + " 加入议员");
                d.dismiss();
                render();
            }
        });
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f);
        b2.setMargins(Ui.dp(10), 0, 0, 0);
        r1.addView(testBtn, b1);
        r1.addView(saveBtn, b2);
        btnRow.addView(r1);
        box.addView(btnRow);

        d.setContentView(box);
        d.show();
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, (int) (act.getResources().getDisplayMetrics().heightPixels * 0.82f));
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
    }

    // ----------------------- 主持人 -----------------------

    private void buildHostSection() {
        LinearLayout card = sectionCard("主持人", "负责最后的共识整合与文件分工拆解；不选则自动用第一位议员。");
        final TextView hostTv = Ui.pillBtn(act, currentHostLabel() + "　▾", Ui.ACCENT);
        hostTv.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        hostTv.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
        hostTv.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                final List<Member> avail = act.config.availableMembers();
                List<String> labels = new ArrayList<String>();
                labels.add("自动（第一位议员）");
                final List<String> keys = new ArrayList<String>();
                keys.add("");
                for (Member m : avail) {
                    labels.add(m.chipName());
                    keys.add(m.key);
                }
                new android.app.AlertDialog.Builder(act)
                        .setTitle("选择主持人")
                        .setItems(labels.toArray(new String[0]), new android.content.DialogInterface.OnClickListener() {
                            @Override public void onClick(android.content.DialogInterface dialog, int which) {
                                act.config.host = keys.get(which);
                                act.config.save();
                                hostTv.setText(currentHostLabel() + "　▾");
                            }
                        })
                        .show();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(10), 0, 0);
        card.addView(hostTv, lp);
    }

    private String currentHostLabel() {
        String h = act.config.host;
        if (h == null || h.isEmpty()) return "自动（第一位议员）";
        for (Member m : act.config.availableMembers()) if (m.key.equals(h)) return m.chipName();
        return "自动（第一位议员）";
    }

    // ----------------------- 生成参数 -----------------------

    private void buildParamsSection() {
        LinearLayout card = sectionCard("生成参数", "");

        LinearLayout row1 = Ui.hbox(act);
        row1.setPadding(0, Ui.dp(8), 0, 0);
        TextView tl = Ui.tv(act, "Temperature（随机性，0~1）", 13, Ui.SUB, false);
        row1.addView(tl, Ui.lpw1());
        final TextView tval = Ui.tv(act, String.format(Locale.US, "%.2f", act.config.temperature), 13, Ui.ACCENT, true);
        row1.addView(tval);
        card.addView(row1);

        SeekBar sb = new SeekBar(act);
        sb.setMax(20); // 0.00 ~ 1.00（步长 0.05）
        sb.setProgress((int) Math.round(act.config.temperature * 20));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                double t = progress / 20.0;
                tval.setText(String.format(Locale.US, "%.2f", t));
                act.config.temperature = t;
                act.config.save();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        card.addView(sb);

        TextView hint = Ui.tv(act, "已开启兼容保护时，遇到推理模型不支持 temperature / max_tokens 会自动降级参数重试，无需手动调整。", 11, Ui.MUTED, false);
        hint.setPadding(0, Ui.dp(4), 0, Ui.dp(10));
        card.addView(hint);

        LinearLayout prow = Ui.hbox(act);
        prow.addView(Ui.tv(act, "并发请求数（限流时调小）", 13, Ui.SUB, false));
        View fx = new View(act); prow.addView(fx, new LinearLayout.LayoutParams(0, 1, 1f));
        LinearLayout seg = Ui.hbox(act); seg.setBackground(Ui.round(Ui.FIELD, 12));
        final TextView[] pv = new TextView[3];
        final int[] curP = {act.config.parallel};
        final Runnable r = new Runnable() {
            @Override public void run() {
                for (int i = 0; i < 3; i++) {
                    boolean sel = pv[i] != null && (i + 1) == curP[0];
                    pv[i].setBackground(Ui.round(sel ? Ui.ACCENT : 0x00000000, 9));
                    pv[i].setTextColor(sel ? Color.WHITE : Ui.MUTED);
                }
            }
        };
        for (int i = 1; i <= 3; i++) {
            final int val = i;
            TextView tv = Ui.tv(act, String.valueOf(i), 13, Ui.MUTED, true);
            tv.setGravity(Gravity.CENTER);
            tv.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(40), Ui.dp(30)));
            tv.setClickable(true);
            tv.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { curP[0] = val; act.config.parallel = val; act.config.save(); r.run(); } });
            pv[i - 1] = tv; seg.addView(tv);
        }
        prow.addView(seg); card.addView(prow); r.run();

        Switch compat = new Switch(act);
        compat.setText("接口兼容模式（自动重试 429 限流 / 参数降级 / 非流式回退）");
        compat.setTextColor(Ui.TEXT); compat.setTextSize(12.5f);
        compat.setChecked(act.config.compatMode);
        compat.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean c) { act.config.compatMode = c; act.config.save(); }
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.setMargins(0, Ui.dp(12), 0, 0);
        card.addView(compat, clp);
    }

    // ----------------------- 关于 -----------------------

    private void buildAboutSection() {
        LinearLayout card = sectionCard("关于智创聚核", "开源项目 · 由 AI 设计编写");
        card.addView(Ui.tv(act, "智创聚核 v2.6\n· 纯原生 Android 应用：界面 100% 原生 View，不含 WebView、不加载网页。\n· 多模型圆桌讨论 + 自定义模型接口 + 插件系统 + 手机本地编译原生 APK（ECJ + D8 + v2 签名）。\n· 全新「石墨仪表台」视觉：深炭底 · 磷光酸橙信号色 · 发丝分隔线 · 实体键帽按键。\n· AI 创作声明：本项目架构、代码与文档由 AI 助手（豆包）独立设计编写，人类提出创意需求与验收标准，已在 GitHub 开源（MIT License）。\n· 当前存储目录：" + act.store.baseDir().getAbsolutePath(), 12, Ui.MUTED, false));
        TextView shareBtn = Ui.ghostBtn(act, "分享给朋友 · 开源地址与下载");
        LinearLayout.LayoutParams shlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        shlp.setMargins(0, Ui.dp(12), 0, 0);
        shareBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                act.shareText("智创聚核（NexusForge）——手机上多模型圆桌讨论、并现场编译原生 APK 的开源安卓应用。\n下载：https://github.com/jdjdhs564646/NexusForge/releases/latest\n仓库：https://github.com/jdjdhs564646/NexusForge", "智创聚核 NexusForge");
            }
        });
        card.addView(shareBtn, shlp);
    }

    // ----------------------- 小工具 -----------------------

    private TextView fieldLabel(String s) {
        TextView t = Ui.tv(act, s, 12, Ui.SUB, false);
        t.setPadding(0, Ui.dp(10), 0, Ui.dp(4));
        return t;
    }

    private EditText formField(LinearLayout parent, String label, String value, String hint, boolean password) {
        parent.addView(fieldLabel(label));
        EditText et = password ? Ui.passwordField(act, hint, 13) : Ui.field(act, hint, 13);
        et.setText(value == null ? "" : value);
        parent.addView(et, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return et;
    }
}
