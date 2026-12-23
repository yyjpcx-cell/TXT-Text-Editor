package com.yyjpcx.txteditor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.Spannable;
import android.text.style.ForegroundColorSpan;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {
    private static final int OPEN_FILE = 1;
    private static final int SAVE_FILE = 2;
    private static final int MAX_HISTORY = 100;
    private EditText editor;
    private TextView title, status;
    private Uri currentUri;
    private String currentName = "未命名.txt";
    private boolean dirty = false;
    private boolean loading = false;
    private android.content.SharedPreferences prefs;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("draft", MODE_PRIVATE);
        buildUi();
        String draft = prefs.getString("text", "");
        if (!draft.isEmpty()) {
            editor.setText(draft);
            dirty = prefs.getBoolean("dirty", false);
            updateStatus();
        }
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(14), dp(10), dp(14), dp(8));
        root.setBackgroundColor(0xFFFAFAFA);

        // Respect Android status/navigation bar insets so the title never
        // overlaps notification icons and the bottom status stays above navigation.
        getWindow().setStatusBarColor(0xFFFAFAFA);
        getWindow().setNavigationBarColor(0xFFFAFAFA);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(
                    dp(14),
                    dp(10) + insets.getSystemWindowInsetTop(),
                    dp(14),
                    dp(8) + insets.getSystemWindowInsetBottom());
            return insets;
        });

        title = new TextView(this);
        title.setText("TXT 文本编辑器");
        title.setTextColor(0xFF202124);
        title.setTextSize(21);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setPadding(dp(4), dp(8), dp(4), dp(12));
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        addButton(actions, "新建", v -> newDocument());
        addButton(actions, "打开", v -> openDocument());
        addButton(actions, "保存", v -> saveDocument());
        addButton(actions, "另存为", v -> saveAs());
        root.addView(actions);

        LinearLayout second = new LinearLayout(this);
        second.setOrientation(LinearLayout.HORIZONTAL);
        addButton(second, "查找", v -> findText());
        addButton(second, "全选", v -> editor.selectAll());
        addButton(second, "清空", v -> confirmClear());
        addButton(second, "历史记录", v -> showHistory());
        root.addView(second);

        LinearLayout third = new LinearLayout(this);
        third.setOrientation(LinearLayout.HORIZONTAL);
        addButton(third, "智能排版", v -> smartFormat());
        addButton(third, "语法检查", v -> checkText());
        addButton(third, "字号", v -> chooseFontSize());
        root.addView(third);

        ScrollView scroll = new ScrollView(this);
        editor = new EditText(this);
        editor.setTextSize(prefs.getInt("font_size", 17));
        editor.setTextColor(0xFF202124);
        editor.setHint("在这里输入文本…");
        editor.setGravity(Gravity.TOP | Gravity.START);
        editor.setTypeface(android.graphics.Typeface.MONOSPACE);
        editor.setPadding(dp(12), dp(12), dp(12), dp(12));
        editor.setBackgroundColor(0xFFFFFFFF);
        editor.setMinLines(12);
        editor.setTextIsSelectable(true);
        scroll.addView(editor, new ScrollView.LayoutParams(-1, -1));
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(-1, 0, 1);
        ep.topMargin = dp(10);
        ep.bottomMargin = dp(8);
        root.addView(scroll, ep);

        status = new TextView(this);
        status.setTextColor(0xFF777777);
        status.setTextSize(12);
        status.setPadding(dp(4), dp(5), dp(4), dp(5));
        root.addView(status);
        setContentView(root);

        editor.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void onTextChanged(CharSequence s, int st, int before, int count) {
                if (!loading) {
                    dirty = true;
                    updateStatus();
                    prefs.edit().putString("text", s.toString()).putBoolean("dirty", true).apply();
                }
            }
            @Override public void afterTextChanged(Editable e) { highlightNumericPrefix(e); }
        });
        updateStatus();
    }


    // Highlight the numeric/IP token immediately before # on each line.
    // Foreground spans affect display only; the saved text remains unchanged.
    private void highlightNumericPrefix(Editable editable) {
        ForegroundColorSpan[] oldSpans = editable.getSpans(0, editable.length(), ForegroundColorSpan.class);
        for (ForegroundColorSpan span : oldSpans) {
            editable.removeSpan(span);
        }
        Pattern pattern = Pattern.compile("([0-9][0-9.:]*)(?=#)");
        Matcher matcher = pattern.matcher(editable);
        while (matcher.find()) {
            editable.setSpan(new ForegroundColorSpan(0xFF168BD2),
                    matcher.start(1), matcher.end(1), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }


    private void chooseFontSize() {
        int savedSize = prefs.getInt("font_size", 17);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(24), dp(12), dp(24), dp(8));

        TextView preview = new TextView(this);
        preview.setText("TXT 文本预览  140.235.96.176:443#IPv6|HK");
        preview.setTextColor(0xFF202124);
        preview.setTextSize(savedSize);
        preview.setPadding(0, dp(8), 0, dp(12));
        panel.addView(preview);

        TextView value = new TextView(this);
        value.setText("当前字号：" + savedSize + " sp");
        value.setTextColor(0xFF555555);
        panel.addView(value);

        SeekBar slider = new SeekBar(this);
        slider.setMax(38); // 10sp - 48sp
        slider.setProgress(savedSize - 10);
        panel.addView(slider);

        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int size = progress + 10;
                value.setText("当前字号：" + size + " sp");
                preview.setTextSize(size);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        new AlertDialog.Builder(this)
            .setTitle("自定义文字大小")
            .setView(panel)
            .setNegativeButton("取消", null)
            .setNeutralButton("恢复默认", (dialog, which) -> applyFontSize(17))
            .setPositiveButton("应用", (dialog, which) -> applyFontSize(slider.getProgress() + 10))
            .show();
    }

    private void applyFontSize(int size) {
        int safeSize = Math.max(10, Math.min(48, size));
        editor.setTextSize(safeSize);
        prefs.edit().putInt("font_size", safeSize).apply();
        toast("文字大小已设置为 " + safeSize + " sp");
    }

    private void addButton(LinearLayout row, String text, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(13);
        b.setAllCaps(false);
        b.setOnClickListener(click);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(46), 1);
        p.setMargins(dp(2), 0, dp(2), 0);
        row.addView(b, p);
    }

    private int dp(float v) { return (int)(v * getResources().getDisplayMetrics().density + 0.5f); }

    private void updateStatus() {
        if (status == null || editor == null) return;
        String s = editor.getText().toString();
        int lines = s.isEmpty() ? 1 : s.split("\\n", -1).length;
        status.setText((dirty ? "● 未保存" : "已保存") + "    " + s.length() + " 字符    " + lines + " 行");
        title.setText(currentName + (dirty ? " *" : ""));
    }

    private void openDocument() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("text/*");
        startActivityForResult(i, OPEN_FILE);
    }

    private void saveAs() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TITLE, currentName.endsWith(".txt") ? currentName : currentName + ".txt");
        startActivityForResult(i, SAVE_FILE);
    }

    private void saveDocument() {
        if (currentUri == null) { saveAs(); return; }
        writeTo(currentUri);
    }

    private void writeTo(Uri uri) {
        try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
            if (out == null) throw new Exception("无法打开文件");
            out.write(editor.getText().toString().getBytes(StandardCharsets.UTF_8));
            out.flush();
            currentUri = uri;
            addHistory(uri, currentName);
            dirty = false;
            prefs.edit().putString("text", editor.getText().toString()).putBoolean("dirty", false).apply();
            updateStatus();
            toast("保存成功");
        } catch (Exception e) { toast("保存失败：" + e.getMessage()); }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (request == OPEN_FILE) {
            try (InputStream in = getContentResolver().openInputStream(uri);
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                if (in == null) throw new Exception("无法读取文件");
                try { getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) {}
                byte[] buf = new byte[8192]; int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                loading = true;
                editor.setText(new String(out.toByteArray(), StandardCharsets.UTF_8));
                loading = false;
                currentUri = uri;
                String name = uri.getLastPathSegment();
                if (name != null && name.contains(":")) name = name.substring(name.lastIndexOf(':') + 1);
                currentName = name == null ? "文本文件.txt" : name;
                dirty = false;
                prefs.edit().putString("text", editor.getText().toString()).putBoolean("dirty", false).apply();
                updateStatus();
                toast("打开成功");
            } catch (Exception e) { loading = false; toast("打开失败：" + e.getMessage()); }
        } else if (request == SAVE_FILE) {
            currentUri = uri;
            currentName = uri.getLastPathSegment() == null ? "文本文件.txt" : uri.getLastPathSegment();
            writeTo(uri);
        }
    }


    // 最近打开/保存的文件历史，保存在应用私有 SharedPreferences 中。
    private JSONArray readHistory() {
        try { return new JSONArray(prefs.getString("history", "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }

    private void saveHistory(JSONArray items) {
        prefs.edit().putString("history", items.toString()).apply();
    }

    private void addHistory(Uri uri, String name) {
        if (uri == null) return;
        JSONArray oldItems = readHistory();
        JSONArray updated = new JSONArray();
        JSONObject item = new JSONObject();
        try {
            item.put("uri", uri.toString());
            item.put("name", name == null ? "文本文件.txt" : name);
            item.put("time", System.currentTimeMillis());
            updated.put(item);
            for (int i = 0; i < oldItems.length() && updated.length() < MAX_HISTORY; i++) {
                JSONObject old = oldItems.optJSONObject(i);
                if (old == null || uri.toString().equals(old.optString("uri"))) continue;
                updated.put(old);
            }
            saveHistory(updated);
        } catch (Exception ignored) {}
    }

    private void showHistory() {
        JSONArray items = readHistory();
        if (items.length() == 0) {
            new AlertDialog.Builder(this).setTitle("历史记录")
                .setMessage("还没有打开或保存过文件。")
                .setPositiveButton("知道了", null).show();
            return;
        }
        String[] labels = new String[items.length()];
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null) { labels[i] = "未知文件"; continue; }
            long time = item.optLong("time", 0);
            String date = time > 0 ? new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(new Date(time)) : "";
            labels[i] = item.optString("name", "文本文件.txt") + "\\n" + date;
        }
        new AlertDialog.Builder(this).setTitle("历史记录（最近 " + items.length() + " 条）")
            .setItems(labels, (dialog, which) -> openHistoryItem(which))
            .setNeutralButton("清空历史", (dialog, which) -> new AlertDialog.Builder(this)
                .setMessage("确定清空全部历史记录？")
                .setNegativeButton("取消", null)
                .setPositiveButton("清空", (d, w) -> { saveHistory(new JSONArray()); toast("历史记录已清空"); })
                .show())
            .setNegativeButton("关闭", null)
            .setPositiveButton("管理/删除", (dialog, which) -> manageHistory())
            .show();
    }

    private void openHistoryItem(int index) {
        JSONObject item = readHistory().optJSONObject(index);
        if (item == null) return;
        try {
            Uri uri = Uri.parse(item.getString("uri"));
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setData(uri);
            // 直接通过内容解析器读取，避免依赖外部应用。
            try (InputStream in = getContentResolver().openInputStream(uri);
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                if (in == null) throw new Exception("文件无法访问，可能已被移动或删除");
                byte[] buf = new byte[8192]; int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                loading = true;
                editor.setText(new String(out.toByteArray(), StandardCharsets.UTF_8));
                loading = false;
                currentUri = uri;
                currentName = item.optString("name", "文本文件.txt");
                dirty = false;
                prefs.edit().putString("text", editor.getText().toString()).putBoolean("dirty", false).apply();
                addHistory(uri, currentName);
                updateStatus();
                toast("已从历史记录打开");
            }
        } catch (Exception e) {
            loading = false;
            toast("打开失败：" + e.getMessage());
        }
    }

    private void manageHistory() {
        JSONArray items = readHistory();
        if (items.length() == 0) { toast("历史记录为空"); return; }
        String[] labels = new String[items.length()];
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            labels[i] = item == null ? "未知文件" : item.optString("name", "文本文件.txt");
        }
        new AlertDialog.Builder(this).setTitle("选择要删除的记录")
            .setItems(labels, (dialog, which) -> {
                JSONArray current = readHistory();
                JSONArray remaining = new JSONArray();
                for (int i = 0; i < current.length(); i++) {
                    if (i != which) remaining.put(current.opt(i));
                }
                saveHistory(remaining);
                toast("已删除历史记录");
            }).setNegativeButton("关闭", null).show();
    }


    // 轻量离线排版：统一换行、清理行尾空格、压缩多余空行。
    private void smartFormat() {
        String source = editor.getText().toString();
        if (source.trim().isEmpty()) { toast("没有可排版的内容"); return; }
        String normalized = source.replace("\\r\\n", "\\n").replace("\\r", "\\n");
        String[] lines = normalized.split("\\n", -1);
        StringBuilder result = new StringBuilder();
        int blankCount = 0;
        for (String line : lines) {
            String clean = line.replaceAll("[\\\\t ]+$", "");
            if (clean.trim().isEmpty()) {
                blankCount++;
                if (blankCount <= 2) result.append('\n');
            } else {
                blankCount = 0;
                result.append(clean).append('\n');
            }
        }
        String formatted = result.toString().replaceAll("^\\n+", "").replaceAll("\\n+$", "");
        if (!formatted.equals(source)) {
            int cursor = Math.min(editor.getSelectionStart(), formatted.length());
            editor.setText(formatted);
            editor.setSelection(Math.max(0, cursor));
            toast("智能排版完成");
        } else toast("文本格式已经整齐");
    }

    // 本地启发式检查，不上传文本；适用于普通中英文段落。
    private void checkText() {
        String source = editor.getText().toString();
        if (source.trim().isEmpty()) { toast("没有可检查的内容"); return; }
        java.util.ArrayList<String> issues = new java.util.ArrayList<>();
        java.util.ArrayDeque<Character> brackets = new java.util.ArrayDeque<>();
        java.util.ArrayDeque<Integer> bracketLines = new java.util.ArrayDeque<>();
        int line = 1;
        boolean inDouble = false, inSingle = false, inChineseQuote = false;
        int trailingSpaces = 0, repeatedPunctuation = 0, spacesBeforePunctuation = 0;
        for (int i = 0; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '\n') { line++; continue; }
            if (c == ' ' || c == '\t') {
                int j = i;
                while (j < source.length() && (source.charAt(j) == ' ' || source.charAt(j) == '\t')) j++;
                if (j < source.length() && "，。！？；：,.!?;:".indexOf(source.charAt(j)) >= 0) spacesBeforePunctuation++;
            }
            if ("，。！？；：,.!?;:".indexOf(c) >= 0 && i + 1 < source.length()
                    && source.charAt(i + 1) == c) repeatedPunctuation++;
            if (c == '"' && !inSingle && !inChineseQuote) inDouble = !inDouble;
            else if (c == '\'' && !inDouble && !inChineseQuote) inSingle = !inSingle;
            else if (c == '“' && !inDouble && !inSingle) inChineseQuote = true;
            else if (c == '”' && inChineseQuote) inChineseQuote = false;

            if (c == '(' || c == '（' || c == '[' || c == '【' || c == '{') {
                brackets.push(c); bracketLines.push(line);
            } else if (c == ')' || c == '）' || c == ']' || c == '】' || c == '}') {
                char expected = c == ')' ? '(' : c == '）' ? '（' : c == ']' ? '[' : c == '】' ? '【' : '{';
                if (brackets.isEmpty() || brackets.peek() != expected) {
                    if (issues.size() < 20) issues.add("第 " + line + " 行：右括号 " + c + " 缺少匹配的左括号");
                } else { brackets.pop(); bracketLines.pop(); }
            }
        }
        String[] rows = source.split("\\n", -1);
        for (int i = 0; i < rows.length; i++) {
            if (!rows[i].isEmpty() && (rows[i].endsWith(" ") || rows[i].endsWith("\\t"))) trailingSpaces++;
        }
        while (!brackets.isEmpty() && issues.size() < 20) {
            char open = brackets.removeLast();
            int openLine = bracketLines.removeLast();
            issues.add("第 " + openLine + " 行：左括号 " + open + " 未闭合");
        }
        if (inDouble) issues.add("双引号 \" 未闭合");
        if (inSingle) issues.add("单引号 ' 未闭合");
        if (inChineseQuote) issues.add("中文引号“”未成对");
        if (trailingSpaces > 0) issues.add(trailingSpaces + " 行存在行尾空格");
        if (spacesBeforePunctuation > 0) issues.add(spacesBeforePunctuation + " 处标点前存在多余空格");
        if (repeatedPunctuation > 0) issues.add(repeatedPunctuation + " 处连续重复标点，请检查是否多打");
        if (issues.isEmpty()) {
            new AlertDialog.Builder(this).setTitle("语法检查")
                .setMessage("未发现明显的格式或标点问题。\\n\\n提示：这是离线基础检查，不能替代专业语法校对。")
                .setPositiveButton("完成", null).show();
        } else {
            StringBuilder report = new StringBuilder("发现 " + issues.size() + " 项可能的问题：\\n\\n");
            for (String issue : issues) report.append("• ").append(issue).append('\n');
            report.append("\\n这是规则检查结果，请结合语境判断。");
            new AlertDialog.Builder(this).setTitle("语法检查结果")
                .setMessage(report.toString()).setPositiveButton("知道了", null).show();
        }
    }

    private void newDocument() {
        if (dirty) {
            new AlertDialog.Builder(this).setMessage("当前内容尚未保存，是否先保存？")
                .setNegativeButton("取消", null)
                .setNeutralButton("不保存", (d,w) -> clearDocument())
                .setPositiveButton("保存", (d,w) -> { saveDocument(); clearDocument(); }).show();
        } else clearDocument();
    }

    private void clearDocument() {
        loading = true; editor.setText(""); loading = false;
        currentUri = null; currentName = "未命名.txt"; dirty = false;
        prefs.edit().putString("text", "").putBoolean("dirty", false).apply();
        updateStatus();
    }

    private void confirmClear() {
        new AlertDialog.Builder(this).setMessage("确定清空当前文本？")
            .setNegativeButton("取消", null).setPositiveButton("清空", (d,w) -> {
                editor.setText("");
            }).show();
    }

    private void findText() {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("输入要查找的内容");
        new AlertDialog.Builder(this).setTitle("查找文本").setView(input)
            .setNegativeButton("取消", null).setPositiveButton("查找", (d,w) -> {
                String q = input.getText().toString();
                if (q.isEmpty()) return;
                String all = editor.getText().toString();
                int start = Math.max(0, editor.getSelectionStart());
                int at = all.indexOf(q, start);
                if (at < 0) at = all.indexOf(q);
                if (at >= 0) {
                    editor.requestFocus();
                    editor.setSelection(at, at + q.length());
                    ((InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE))
                        .hideSoftInputFromWindow(editor.getWindowToken(), 0);
                } else toast("没有找到：" + q);
            }).show();
    }

    private void toast(String msg) { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show(); }

    @Override protected void onPause() {
        super.onPause();
        if (editor != null) prefs.edit().putString("text", editor.getText().toString())
            .putBoolean("dirty", dirty).apply();
    }
}
