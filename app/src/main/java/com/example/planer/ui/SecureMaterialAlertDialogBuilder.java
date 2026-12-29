package com.example.planer.ui;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * Тот же MaterialAlertDialogBuilder, но создаваемый диалог сразу получает
 * FLAG_SECURE. Флаг нужно ставить до show(), иначе он может не примениться.
 */
public class SecureMaterialAlertDialogBuilder extends MaterialAlertDialogBuilder {
    public SecureMaterialAlertDialogBuilder(@NonNull Context context) {
        super(context);
    }

    @NonNull
    @Override
    public AlertDialog create() {
        return SecureDialogs.secure(super.create());
    }
}
