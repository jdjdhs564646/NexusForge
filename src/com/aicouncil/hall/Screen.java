package com.aicouncil.hall;

import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

/** 原生页面基类。 */
public abstract class Screen {
    protected final MainActivity act;
    protected final LinearLayout root;

    public Screen(MainActivity a) {
        act = a;
        root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        root.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    public View view() { return root; }

    public abstract void onShow();

    /** 返回 true 表示已消费返回键。 */
    public boolean onBack() { return false; }

    public void onActivityResult(int requestCode, int resultCode, Intent data) { }
}
