package com.aicouncil.hall;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;

/** 文件预览弹窗：文本高亮预览 + 原生 APK / PDF / 图片 / ZIP 等二进制文件专门处理。 */
public class PreviewDialog {

    public interface Listener { void onDeleted(); }

    public static void show(final MainActivity act, final String projectId, final String rel, final Listener listener) {
        final String projectIdF = projectId;
        final File f;
        try {
            File dir = act.store.projectDir(projectIdF);
            f = new File(dir, rel).getCanonicalFile();
        } catch (Exception e) { act.toast("路径异常"); return; }
        if (!f.exists()) { act.toast("文件不存在"); return; }

        final Dialog d = new Dialog(act);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = Ui.vbox(act);
        box.setBackground(Ui.round(Ui.CARD, 20));
        box.setPadding(Ui.dp(16), Ui.dp(14), Ui.dp(16), Ui.dp(14));

        TextView title = Ui.tv(act, rel, 14, Ui.TEXT, true);
        title.setTextIsSelectable(true);
        box.addView(title);
        String mime = FileStore.mimeOf(rel);
        TextView meta = Ui.tv(act, FileStore.humanSize(f.length()) + " · " + (mime == null ? "application/octet-stream" : mime), 11, Ui.MUTED, false);
        meta.setPadding(0, Ui.dp(3), 0, Ui.dp(10));
        box.addView(meta);

        final String ext = FileStore.extOf(rel).toLowerCase();
        final boolean binary = isBinaryExt(ext);

        LinearLayout btnRow = Ui.hbox(act);
        if ("apk".equals(ext)) {
            TextView install = Ui.primaryBtn(act, "安装 APK");
            install.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { act.installApk(projectIdF, rel); }
            });
            TextView share = Ui.ghostBtn(act, "分享");
            share.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    act.shareUri(FileShareProvider.uriFor(act, "projects", projectIdF + "/" + rel), "application/vnd.android.package-archive", rel);
                }
            });
            btnRow.addView(install, Ui.lpw1());
            LinearLayout.LayoutParams slp = Ui.lpw1(); slp.setMargins(Ui.dp(8), 0, 0, 0);
            btnRow.addView(share, slp);
        } else if (binary) {
            TextView open = Ui.primaryBtn(act, "打开 / 分享");
            open.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { act.openPath(projectIdF, rel, mime); }
            });
            btnRow.addView(open, Ui.lpw1());
        } else {
            TextView share = Ui.ghostBtn(act, "分享文件");
            share.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    act.shareUri(FileShareProvider.uriFor(act, "projects", projectIdF + "/" + rel), FileStore.mimeOf(rel), rel);
                }
            });
            btnRow.addView(share, Ui.lpw1());
        }
        TextView delBtn = Ui.ghostBtn(act, "删除");
        delBtn.setTextColor(Ui.RED);
        delBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                new android.app.AlertDialog.Builder(act).setTitle("删除文件").setMessage("确定删除 " + rel + " ？")
                        .setPositiveButton("删除", new android.content.DialogInterface.OnClickListener() {
                            @Override public void onClick(android.content.DialogInterface dd, int w) {
                                act.store.deleteFile(projectIdF, rel);
                                d.dismiss();
                                if (listener != null) listener.onDeleted();
                            }
                        }).setNegativeButton("取消", null).show();
            }
        });
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dlp.setMargins(Ui.dp(8), 0, 0, 0);
        btnRow.addView(delBtn, dlp);
        TextView close = Ui.ghostBtn(act, "关闭");
        close.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { d.dismiss(); } });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.setMargins(Ui.dp(8), 0, 0, 0);
        btnRow.addView(close, clp);
        box.addView(btnRow, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout body = Ui.vbox(act);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        blp.setMargins(0, Ui.dp(10), 0, Ui.dp(10));
        box.addView(body, blp);

        if (binary) {
            if ("apk".equals(ext)) {
                TextView info = Ui.tv(act, "📦 原生 Android 安装包（APK）\n\n这个文件是由议会编码议员编写 Java 源码，在「原生 APK 工厂」插件中通过本机 ECJ 编译 + DEX 转换 + 打包对齐 + v2 签名直接生成的原生安装包，不含任何网页套壳。\n\n点上方「安装 APK」即可调起系统安装器。", 13, Ui.SUB, false);
                info.setPadding(Ui.dp(8), Ui.dp(8), Ui.dp(8), Ui.dp(8));
                body.addView(info);
            } else if (ext.matches("png|jpg|jpeg|webp|gif")) {
                ImageView iv = new ImageView(act);
                Bitmap bm = BitmapFactory.decodeFile(f.getAbsolutePath());
                if (bm != null) { iv.setImageBitmap(bm); iv.setScaleType(ImageView.ScaleType.FIT_CENTER); }
                else body.addView(Ui.tv(act, "图片解码失败，可直接打开/分享。", 13, Ui.MUTED, false));
                body.addView(iv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
            } else {
                body.addView(Ui.tv(act, "二进制文件不支持直接文本预览。\n\n可点击上方「打开 / 分享」调用手机上的对应应用（如 PDF 阅读器、解压工具）查看，或导出到手机存储。", 13, Ui.SUB, false));
            }
        } else {
            String text = act.store.readFile(projectIdF, rel, 60000);
            if (text != null && text.startsWith("\uFEFF")) text = text.substring(1);
            android.widget.ScrollView sv = new android.widget.ScrollView(act);
            TextView tv = Ui.tv(act, "", 13, Ui.TEXT, false);
            tv.setText(Md.render(text));
            tv.setTextIsSelectable(true);
            sv.addView(tv);
            body.addView(sv);
        }

        d.setContentView(box);
        d.show();
        if (d.getWindow() != null) {
            d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            d.getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT, (int) (act.getResources().getDisplayMetrics().heightPixels * 0.84f));
        }
    }

    private static boolean isBinaryExt(String ext) {
        return ext.matches("apk|zip|pdf|png|jpg|jpeg|webp|gif|mp3|mp4|docx|xlsx|pptx");
    }
}
