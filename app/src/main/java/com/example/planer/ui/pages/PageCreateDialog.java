package com.example.planer.ui.pages;

import android.content.Context;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;

import androidx.appcompat.app.AlertDialog;

import com.example.planer.R;
import com.example.planer.data.PlannerPage;
import com.example.planer.data.PlannerRepository;
import com.example.planer.ui.SecureMaterialAlertDialogBuilder;
import com.example.planer.util.RichText;
import com.example.planer.util.TextTools;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;

public final class PageCreateDialog {
    private PageCreateDialog() {
    }

    public static void show(Context context, PlannerRepository repository) {
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_page_create, null, false);
        TextInputLayout titleLayout = view.findViewById(R.id.pageTitleLayout);
        EditText titleInput = view.findViewById(R.id.pageTitleInput);
        EditText purposeInput = view.findViewById(R.id.pagePurposeInput);
        Spinner templateSpinner = view.findViewById(R.id.pageTemplateSpinner);
        TextTools.attach(titleInput, null);
        TextTools.attach(purposeInput, null);

        List<PageTemplates.Template> templates = PageTemplates.all();
        List<String> labels = new ArrayList<>();
        for (PageTemplates.Template template : templates) labels.add(template.label);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(context, R.layout.item_dropdown, labels);
        templateSpinner.setAdapter(adapter);

        AlertDialog dialog = new SecureMaterialAlertDialogBuilder(context)
                .setTitle("Новая страница")
                .setView(view)
                .setPositiveButton("Создать", null)
                .setNegativeButton("Отмена", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String title = RichText.toPlain(titleInput.getText()).trim();
            if (title.isEmpty()) {
                titleLayout.setError("Введите заголовок");
                return;
            }
            int position = templateSpinner.getSelectedItemPosition();
            if (position < 0 || position >= templates.size()) position = 0;
            PageTemplates.Template template = templates.get(position);
            PlannerPage page = new PlannerPage();
            page.title = RichText.toStored(titleInput.getText());
            page.purpose = RichText.toStored(purposeInput.getText());
            page.templateKey = template.key;
            page.contentJson = PageContent.toJson(PageTemplates.contentFor(template.key));
            repository.createPage(page, id -> {
                dialog.dismiss();
                Intent intent = new Intent(context, PageEditorActivity.class);
                intent.putExtra(PageEditorActivity.EXTRA_PAGE_ID, id);
                context.startActivity(intent);
            });
        }));
        dialog.show();
    }
}
