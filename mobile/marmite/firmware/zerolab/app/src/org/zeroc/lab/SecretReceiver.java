package org.zeroc.lab;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Приём секретного кода звонилки *#*#93767#*#* (ZEROS): открывает ZerOS Lab.
 */
public class SecretReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        Intent i = new Intent(context, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        context.startActivity(i);
    }
}
