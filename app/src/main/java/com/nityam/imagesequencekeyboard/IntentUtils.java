package com.nityam.imagesequencekeyboard;

import android.content.Context;
import android.content.Intent;

public final class IntentUtils {
    private IntentUtils() {
    }

    public static void openMainActivity(Context context) {
        Intent intent = new Intent(context, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
    }
}
