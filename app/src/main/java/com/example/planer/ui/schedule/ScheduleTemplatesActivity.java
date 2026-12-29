package com.example.planer.ui.schedule;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.example.planer.R;
import com.example.planer.data.PlannerRepository;
import com.example.planer.data.ScheduleEntry;
import com.example.planer.data.ScheduleTemplate;
import com.example.planer.ui.SecureActivity;
import com.example.planer.ui.SecureMaterialAlertDialogBuilder;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;

public class ScheduleTemplatesActivity extends SecureActivity {
    private PlannerRepository repository;
    private LinearLayout container;
    private final List<ScheduleTemplate> templates = new ArrayList<>();
    private final List<ScheduleEntry> entries = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_schedule_templates);
        repository = PlannerRepository.get(this);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
        container = findViewById(R.id.templateListContainer);
        findViewById(R.id.addTemplateButton).setOnClickListener(v -> showNameDialog(null));

        repository.scheduleTemplates().observe(this, list -> {
            templates.clear();
            templates.addAll(list);
            render();
        });
        repository.scheduleEntries().observe(this, list -> {
            entries.clear();
            entries.addAll(list);
            render();
        });
    }

    private void render() {
        if (container == null) return;
        container.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);
        for (ScheduleTemplate template : templates) {
            View row = inflater.inflate(R.layout.item_schedule_template_row, container, false);
            TextView name = row.findViewById(R.id.templateName);
            TextView meta = row.findViewById(R.id.templateMeta);
            MaterialSwitch enabled = row.findViewById(R.id.templateEnabled);
            ImageButton rename = row.findViewById(R.id.templateRename);
            ImageButton delete = row.findViewById(R.id.templateDelete);

            name.setText(template.name);
            int count = 0;
            for (ScheduleEntry entry : entries) {
                if (entry.templateId != null && entry.templateId == template.id) count++;
            }
            meta.setText(template.enabled
                    ? (count == 0 ? "Включён, событий нет" : "Включён · событий: " + count)
                    : (count == 0 ? "Выключен, событий нет" : "Выключен · событий: " + count));

            enabled.setChecked(template.enabled);
            enabled.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (template.enabled == isChecked) return;
                template.enabled = isChecked;
                repository.updateScheduleTemplate(template, null);
            });

            row.setOnClickListener(v -> openTemplate(template));
            row.findViewById(R.id.templateOpen).setOnClickListener(v -> openTemplate(template));
            rename.setOnClickListener(v -> showNameDialog(template));
            delete.setVisibility(templates.size() > 1 ? View.VISIBLE : View.GONE);
            delete.setOnClickListener(v -> confirmDelete(template));
            container.addView(row);
        }
    }

    private void openTemplate(ScheduleTemplate template) {
        Intent intent = new Intent(this, ScheduleTemplateActivity.class);
        intent.putExtra(ScheduleTemplateActivity.EXTRA_TEMPLATE_ID, template.id);
        startActivity(intent);
    }

    private void showNameDialog(ScheduleTemplate template) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_template_name, null, false);
        TextInputLayout layout = view.findViewById(R.id.templateNameLayout);
        EditText input = view.findViewById(R.id.templateNameInput);
        if (template != null) input.setText(template.name);

        AlertDialog dialog = new SecureMaterialAlertDialogBuilder(this)
                .setTitle(template == null ? "Новый шаблон" : "Название шаблона")
                .setView(view)
                .setPositiveButton("Сохранить", null)
                .setNegativeButton("Отмена", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = input.getText().toString().trim();
            if (name.isEmpty()) {
                layout.setError("Введите название");
                return;
            }
            if (template == null) {
                repository.createScheduleTemplate(name, true, id -> dialog.dismiss());
            } else {
                template.name = name;
                repository.updateScheduleTemplate(template, dialog::dismiss);
            }
        }));
        dialog.show();
    }

    private void confirmDelete(ScheduleTemplate template) {
        new SecureMaterialAlertDialogBuilder(this)
                .setTitle("Удалить шаблон?")
                .setMessage("События шаблона исчезнут из расписания. Задачи, уже записанные на даты, останутся в разделе «Дела».")
                .setPositiveButton("Удалить", (dialog, which) ->
                        repository.deleteScheduleTemplate(template.id, null))
                .setNegativeButton("Отмена", null)
                .show();
    }
}
