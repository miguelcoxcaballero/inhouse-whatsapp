package com.inhouse.whatsapp;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

public final class NotificationActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Intent open = new Intent(this, MainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (getIntent().getData() != null) {
            open.putExtra("provider", getIntent().getData().getLastPathSegment());
        }
        startActivity(open);
        finish();
    }
}
