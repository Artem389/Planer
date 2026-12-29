package com.example.planer.ui;

import android.app.Dialog;
import android.view.Window;
import android.view.WindowManager;

/**
 * Помечает окно диалога как защищённое: его содержимое не попадает в снимки
 * экрана, запись экрана и превью списка недавних приложений.
 */
public final class SecureDialogs {
    private SecureDialogs() {
    }

    public static <T extends Dialog> T secure(T dialog) {
        Window window = dialog.getWindow();
        if (window != null) {
            window.setFlags(WindowManager.LayoutParams.FLAG_SECURE,
                    WindowManager.LayoutParams.FLAG_SECURE);
        }
        return dialog;
    }
}
