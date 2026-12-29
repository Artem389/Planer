package com.example.planer.ui.schedule;

import android.app.TimePickerDialog;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.example.planer.R;
import com.example.planer.data.Category;
import com.example.planer.data.PlannerRepository;
import com.example.planer.data.ScheduleEntry;
import com.example.planer.util.DateUtils;
import com.example.planer.util.RichText;
import com.example.planer.util.ScheduleRepeat;
import com.example.planer.util.TextTools;
import com.google.android.material.button.MaterialButton;
import com.example.planer.ui.SecureDialogs;
import com.example.planer.ui.SecureMaterialAlertDialogBuilder;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Редактор события недельного шаблона. Задачи и статусы сюда не входят:
 * они относятся к конкретной дате и живут как задача, связанная с событием.
 */
public final class ScheduleEntryDialog {
    private ScheduleEntryDialog() {
    }

    public static void show(Context context, PlannerRepository repository, List<Category> categories,
                            long defaultCategoryId, int dayOfWeek, ScheduleEntry entry) {
        show(context, repository, categories, defaultCategoryId, 0, dayOfWeek, entry);
    }

    public static void show(Context context, PlannerRepository repository, List<Category> categories,
                            long defaultCategoryId, long templateId, int dayOfWeek, ScheduleEntry entry) {
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_schedule_entry, null, false);
        TextInputLayout titleLayout = view.findViewById(R.id.entryTitleLayout);
        EditText titleInput = view.findViewById(R.id.entryTitleInput);
        TextInputLayout categoryField = view.findViewById(R.id.entryCategoryField);
        MaterialAutoCompleteTextView categoryDropdown = view.findViewById(R.id.entryCategoryDropdown);
        MaterialAutoCompleteTextView repeatDropdown = view.findViewById(R.id.entryRepeatDropdown);
        android.widget.TextView repeatHint = view.findViewById(R.id.entryRepeatHint);
        MaterialButton startButton = view.findViewById(R.id.entryStartButton);
        MaterialButton endButton = view.findViewById(R.id.entryEndButton);
        MaterialButton clearTimesButton = view.findViewById(R.id.entryClearTimesButton);

        final boolean isNew = entry == null;
        final String[] startTime = {null};
        final String[] endTime = {null};
        TextTools.attach(titleInput, null);
        if (entry != null) {
            titleInput.setText(RichText.fromStored(entry.title));
            startTime[0] = entry.startTime;
            endTime[0] = entry.endTime;
        }

        final long[] selectedCategory = {isNew ? defaultCategoryId : entry.categoryId};
        List<String> categoryNames = new ArrayList<>();
        for (Category category : categories) categoryNames.add(category.name);
        ArrayAdapter<String> categoryAdapter = new ArrayAdapter<>(
                context, R.layout.item_dropdown, categoryNames);
        categoryDropdown.setAdapter(categoryAdapter);
        int categoryIndex = 0;
        for (int i = 0; i < categories.size(); i++) {
            if (categories.get(i).id == selectedCategory[0]) categoryIndex = i;
        }
        if (!categories.isEmpty()) {
            selectedCategory[0] = categories.get(categoryIndex).id;
            categoryDropdown.setText(categoryNames.get(categoryIndex), false);
        }
        categoryDropdown.setOnItemClickListener((parent, v, position, id) -> {
            if (position >= 0 && position < categories.size()) {
                selectedCategory[0] = categories.get(position).id;
            }
        });

        final int[] repeatOptions = ScheduleRepeat.OPTIONS;
        List<String> repeatNames = new ArrayList<>();
        int repeatIndex = 0;
        for (int i = 0; i < repeatOptions.length; i++) {
            repeatNames.add(ScheduleRepeat.label(repeatOptions[i]));
            if (entry != null && entry.repeatWeeks == repeatOptions[i]) repeatIndex = i;
        }
        ArrayAdapter<String> repeatAdapter = new ArrayAdapter<>(
                context, R.layout.item_dropdown, repeatNames);
        repeatDropdown.setAdapter(repeatAdapter);
        repeatDropdown.setText(repeatNames.get(repeatIndex), false);
        final int[] selectedRepeat = {repeatOptions[repeatIndex]};
        repeatDropdown.setOnItemClickListener((parent, v, position, id) -> {
            if (position >= 0 && position < repeatOptions.length) {
                selectedRepeat[0] = repeatOptions[position];
            }
        });

        Runnable updateRepeatHint = () -> {
            int weeks = selectedRepeat[0];
            if (weeks <= 1) {
                repeatHint.setText("Повторяется каждую неделю");
                return;
            }
            String anchor = resolveAnchorDate(entry, dayOfWeek, weeks);
            LocalDate anchorDate = DateUtils.parseDate(anchor);
            repeatHint.setText(ScheduleRepeat.label(weeks)
                    + (anchorDate == null ? "" : ", начиная с " + DateUtils.formatDate(anchorDate)));
        };
        repeatDropdown.setOnItemClickListener((parent, v, position, id) -> {
            if (position >= 0 && position < repeatOptions.length) {
                selectedRepeat[0] = repeatOptions[position];
                updateRepeatHint.run();
            }
        });
        updateRepeatHint.run();

        updateTimes(context, startButton, endButton, clearTimesButton, startTime, endTime);

        startButton.setOnClickListener(v -> {
            LocalTime initial = DateUtils.parseTime(startTime[0]);
            if (initial == null) initial = LocalTime.of(9, 0);
            SecureDialogs.secure(new TimePickerDialog(context, (timePicker, hour, minute) -> {
                startTime[0] = DateUtils.formatTime(LocalTime.of(hour, minute));
                if (endTime[0] != null && endTime[0].compareTo(startTime[0]) <= 0) {
                    endTime[0] = null;
                }
                updateTimes(context, startButton, endButton, clearTimesButton, startTime, endTime);
            }, initial.getHour(), initial.getMinute(), true)).show();
        });

        endButton.setOnClickListener(v -> {
            if (startTime[0] == null) {
                Toast.makeText(context, "Сначала укажите начало", Toast.LENGTH_SHORT).show();
                return;
            }
            LocalTime initial = DateUtils.parseTime(endTime[0]);
            if (initial == null) {
                LocalTime start = DateUtils.parseTime(startTime[0]);
                initial = start == null ? LocalTime.of(10, 0) : start.plusHours(1);
            }
            SecureDialogs.secure(new TimePickerDialog(context, (timePicker, hour, minute) -> {
                String picked = DateUtils.formatTime(LocalTime.of(hour, minute));
                if (startTime[0] != null && picked.compareTo(startTime[0]) <= 0) {
                    Toast.makeText(context, "Конец должен быть позже начала", Toast.LENGTH_SHORT).show();
                    return;
                }
                endTime[0] = picked;
                updateTimes(context, startButton, endButton, clearTimesButton, startTime, endTime);
            }, initial.getHour(), initial.getMinute(), true)).show();
        });

        clearTimesButton.setOnClickListener(v -> {
            startTime[0] = null;
            endTime[0] = null;
            updateTimes(context, startButton, endButton, clearTimesButton, startTime, endTime);
        });

        MaterialAlertDialogBuilder builder = new SecureMaterialAlertDialogBuilder(context)
                .setTitle(isNew ? "Новое событие" : "Событие в шаблоне")
                .setView(view)
                .setPositiveButton("Сохранить", null)
                .setNegativeButton("Отмена", null);
        if (!isNew) builder.setNeutralButton("Удалить", null);
        AlertDialog dialog = builder.create();
        dialog.setOnShowListener(d -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String title = RichText.toPlain(titleInput.getText()).trim();
                if (title.isEmpty()) {
                    titleLayout.setError("Введите название");
                    return;
                }
                String storedTitle = RichText.toStored(titleInput.getText());
                if (selectedCategory[0] == 0) {
                    categoryField.setError("Выберите категорию");
                    return;
                }
                String anchorDate = resolveAnchorDate(entry, dayOfWeek, selectedRepeat[0]);
                if (isNew) {
                    ScheduleEntry created = new ScheduleEntry();
                    created.categoryId = selectedCategory[0];
                    created.dayOfWeek = dayOfWeek;
                    created.title = storedTitle;
                    created.startTime = startTime[0];
                    created.endTime = endTime[0];
                    created.repeatWeeks = selectedRepeat[0];
                    created.anchorDate = anchorDate;
                    created.sortOrder = 0;
                    created.templateId = templateId > 0 ? templateId : null;
                    repository.createScheduleEntry(created, id -> dialog.dismiss());
                } else {
                    ScheduleEntry updated = new ScheduleEntry();
                    updated.id = entry.id;
                    updated.categoryId = selectedCategory[0];
                    updated.dayOfWeek = entry.dayOfWeek;
                    updated.title = storedTitle;
                    updated.startTime = startTime[0];
                    updated.endTime = endTime[0];
                    updated.note = entry.note == null ? "" : entry.note;
                    updated.sortOrder = entry.sortOrder;
                    updated.repeatWeeks = selectedRepeat[0];
                    updated.anchorDate = anchorDate;
                    updated.templateId = entry.templateId != null
                            ? entry.templateId : (templateId > 0 ? templateId : null);
                    repository.updateScheduleEntry(updated, dialog::dismiss);
                }
            });
            if (!isNew) {
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v ->
                        new SecureMaterialAlertDialogBuilder(context)
                                .setTitle("Удалить событие из шаблона?")
                                .setMessage("Задачи, которые уже записаны на конкретные даты, останутся в разделе «Дела».")
                                .setPositiveButton("Удалить", (confirm, which) -> {
                                    repository.deleteScheduleEntry(entry.id, null);
                                    dialog.dismiss();
                                })
                                .setNegativeButton("Отмена", null)
                                .show());
            }
        });
        dialog.show();
    }

    private static String resolveAnchorDate(ScheduleEntry entry, int dayOfWeek, int repeatWeeks) {
        if (repeatWeeks <= 1) return null;
        if (entry != null && entry.repeatWeeks > 1 && entry.anchorDate != null) {
            return entry.anchorDate;
        }
        return ScheduleRepeat.nextOccurrence(dayOfWeek, LocalDate.now()).toString();
    }

    private static void updateTimes(Context context, MaterialButton startButton, MaterialButton endButton,
                                    MaterialButton clearButton, String[] startTime, String[] endTime) {
        startButton.setText(startTime[0] == null ? "Начало" : startTime[0]);
        endButton.setText(endTime[0] == null ? "Конец" : endTime[0]);
        endButton.setEnabled(startTime[0] != null);
        clearButton.setEnabled(startTime[0] != null || endTime[0] != null);
    }
}
