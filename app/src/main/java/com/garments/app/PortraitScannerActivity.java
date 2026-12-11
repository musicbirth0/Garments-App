package com.garments.app;

import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.journeyapps.barcodescanner.CaptureActivity;
import com.journeyapps.barcodescanner.DecoratedBarcodeView;

public class PortraitScannerActivity extends CaptureActivity {
    private boolean torchOn;
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private TextView label(String text, int size, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(text); v.setTextSize(size); v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return v;
    }
    private TextView action(String text) {
        TextView v = label(text, 15, Color.WHITE, true);
        v.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.rgb(38, 53, 66)); bg.setCornerRadius(dp(14));
        v.setBackground(bg);
        v.setPadding(dp(12), dp(12), dp(12), dp(12));
        v.setClickable(true); v.setFocusable(true);
        return v;
    }
    @Override
    protected DecoratedBarcodeView initializeContent() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(15, 23, 32));
        root.setFitsSystemWindows(true);
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(22), dp(20), dp(22), dp(18));
        header.addView(label("CLOTH O FIT", 12, Color.rgb(106, 218, 192), true));
        TextView title = label("Scan barcode", 26, Color.WHITE, true);
        title.setPadding(0, dp(5), 0, dp(5)); header.addView(title);
        header.addView(label("Position the product label inside the frame.", 14, Color.rgb(185, 199, 211), false));
        root.addView(header);
        DecoratedBarcodeView scanner = new DecoratedBarcodeView(this);
        root.addView(scanner, new LinearLayout.LayoutParams(-1, 0, 1f));
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setPadding(dp(20), dp(16), dp(20), dp(22));
        TextView hint = label("Automatic detection  •  No shutter needed", 13, Color.rgb(185, 199, 211), false);
        hint.setGravity(Gravity.CENTER); footer.addView(hint);
        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setPadding(0, dp(16), 0, 0);
        TextView close = action("Cancel");
        close.setOnClickListener(v -> finish());
        TextView torch = action("Flashlight off");
        torch.setOnClickListener(v -> {
            torchOn = !torchOn;
            if (torchOn) scanner.setTorchOn(); else scanner.setTorchOff();
            torch.setText(torchOn ? "Flashlight on" : "Flashlight off");
        });
        if (!getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_CAMERA_FLASH)) {
            torch.setEnabled(false); torch.setAlpha(0.45f);
        }
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, dp(52), 1f);
        left.setMarginEnd(dp(10)); controls.addView(close, left);
        controls.addView(torch, new LinearLayout.LayoutParams(0, dp(52), 1f));
        footer.addView(controls); root.addView(footer);
        setContentView(root);
        return scanner;
    }
}
