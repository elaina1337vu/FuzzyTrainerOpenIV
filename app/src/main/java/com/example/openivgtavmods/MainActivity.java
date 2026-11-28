package com.example.openivgtavmods;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.documentfile.provider.DocumentFile;
import rikka.shizuku.Shizuku;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.BufferedOutputStream;
import com.example.openivgtavmods.rpf.Rpf7Reader;
import com.example.openivgtavmods.rpf.ResourceAssetInspector;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {
    private static final int PICK_FOLDER = 41, PICK_FILE = 42, PICK_RPF = 43, PICK_BACKUP = 44, PICK_RESOURCE_CANDIDATE = 45, PICK_STAGE_DESTINATION = 46, PICK_BUILD_MANIFEST = 47;
    private static final String GAME_PACKAGE = "com.thegwchr.fuzzy";
    private static final String[] SUPPORTED_GAME_VERSIONS = {"1.61.1", "1.73.0"};
    private static final int SHIZUKU_REQUEST_CODE = 7102;
    private Uri rootUri, selectedRpfUri;
    private Rpf7Reader activeReader;
    private String selectedRpfName = "selected.rpf";
    private String pendingResourcePath = "";
    private Uri pendingCandidateUri;
    private String pendingCandidateName = "resource_candidate.bin";
    private Button backupRpfButton;
    private DocumentFile root, enabledDir, disabledDir;
    private LinearLayout page, modList, logBox, rpfList;
    private TextView rpfSummary;
    private TextView gameStatus, gameInstallStatus, modsStatus, logText, shizukuStatus;
    private Switch openIvSwitch, trainerSwitch;
    private final List<String> logs = new ArrayList<>();
    private final Shizuku.OnBinderReceivedListener binderReceivedListener = this::refreshShizuku;
    private final Shizuku.OnBinderDeadListener binderDeadListener = this::refreshShizuku;
    private final Shizuku.OnRequestPermissionResultListener permissionResultListener = (requestCode, grantResult) -> {
        if (requestCode == SHIZUKU_REQUEST_CODE) {
            log(grantResult == android.content.pm.PackageManager.PERMISSION_GRANTED
                    ? "Shizuku permission granted." : "Shizuku permission denied.");
            refreshShizuku();
        }
    };

    @Override public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        buildUi();
        try {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener);
            Shizuku.addBinderDeadListener(binderDeadListener);
            Shizuku.addRequestPermissionResultListener(permissionResultListener);
        } catch (Throwable ignored) { }
        String saved = getPreferences(0).getString("tree", null);
        if (saved != null) { rootUri = Uri.parse(saved); attachFolder(rootUri); }
        refresh();
        refreshShizuku();
    }

    @Override protected void onDestroy() {
        try { Shizuku.removeBinderReceivedListener(binderReceivedListener); Shizuku.removeBinderDeadListener(binderDeadListener); Shizuku.removeRequestPermissionResultListener(permissionResultListener); } catch (Throwable ignored) { }
        super.onDestroy();
    }

    private int dp(float n) { return (int)(n * getResources().getDisplayMetrics().density + .5f); }
    private TextView text(String s, int size, int color) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color); return t;
    }
    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); c.setPadding(dp(18),dp(16),dp(18),dp(16));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(0x443E5A86); bg.setCornerRadius(dp(24)); bg.setStroke(dp(1),0x88D2D8F5); c.setBackground(bg);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1,-2); p.bottomMargin=dp(16); page.addView(c,p); return c;
    }
    private void gap(LinearLayout c, int h) { View v=new View(this); c.addView(v,new LinearLayout.LayoutParams(1,dp(h))); }
    private Button button(String label, int color, Runnable action) {
        Button b=new Button(this); b.setText(label); b.setTextColor(0xFFFFFFFF); b.setAllCaps(false); b.setTextSize(14);
        android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(28)); d.setStroke(dp(1),0x99D8D8F4); b.setBackground(d);
        b.setOnClickListener(v->action.run()); return b;
    }
    private void buildUi() {
        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true);
        page=new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL); page.setPadding(dp(20),dp(26),dp(20),dp(24));
        page.setBackgroundColor(0xFF202F66); scroll.addView(page); setContentView(scroll);
        TextView title=text("OpenIV GTA V Mods",27,0xFFF5F6FF); title.setTypeface(null,1); page.addView(title);
        TextView sub=text("Mod manager for compatible GTA V Android ports",14,0xFFD4D9EF); page.addView(sub); gap(page,20);
        LinearLayout status=card(); status.addView(text("SYSTEM STATUS",12,0xFFBFC8E8)); gap(status,12);
        shizukuStatus=text("Shizuku     Checking service...",14,0xFFFFD18A); status.addView(shizukuStatus); gap(status,8);
        Button shizukuBtn=button("Connect / request Shizuku permission",0xFF477FAD,()->requestShizuku()); status.addView(shizukuBtn,new LinearLayout.LayoutParams(-1,-2)); gap(status,8);
        gameInstallStatus=text("GTA V Fuzzy     Checking installation...",14,0xFFEAF0FF); status.addView(gameInstallStatus); gap(status,8);
        gameStatus=text("Mods folder     Not selected",14,0xFFEAF0FF); status.addView(gameStatus); gap(status,8);
        modsStatus=text("Mods     Disabled / not scanned",14,0xFFEAF0FF); status.addView(modsStatus);
        LinearLayout opts=card(); opts.addView(text("OPTIONS",12,0xFFBFC8E8)); gap(opts,8);
        openIvSwitch=new Switch(this); openIvSwitch.setText("OpenIV folder support"); openIvSwitch.setTextColor(0xFFFFFFFF); openIvSwitch.setChecked(true); openIvSwitch.setEnabled(false); opts.addView(openIvSwitch);
        TextView hint=text("SAF file access: choose a dedicated mod workspace folder. No game APK patching.",12,0xFFCDD3E9); opts.addView(hint); gap(opts,8);
        trainerSwitch=new Switch(this); trainerSwitch.setText("In-game trainer support"); trainerSwitch.setTextColor(0xFFFFFFFF); trainerSwitch.setChecked(false); trainerSwitch.setEnabled(false); opts.addView(trainerSwitch);
        TextView trainerHint=text("Trainer remains unavailable until a compatible Fuzzy trainer format is verified.",12,0xFFCDD3E9); opts.addView(trainerHint);
        LinearLayout actions=card();
        Button choose=button("Select mod workspace folder (SAF)",0xFF477FAD,()->pickFolder()); actions.addView(choose,new LinearLayout.LayoutParams(-1,-2)); gap(actions,8);
        Button importBtn=button("Import mod file",0xFF9B506F,()->pickFile()); actions.addView(importBtn,new LinearLayout.LayoutParams(-1,-2)); gap(actions,8);
        LinearLayout pair=new LinearLayout(this); pair.setOrientation(LinearLayout.HORIZONTAL);
        Button enable=button("Enable all",0xFF477E78,()->setAll(true)); Button disable=button("Disable all",0xFF846B62,()->setAll(false));
        pair.addView(enable,new LinearLayout.LayoutParams(0,-2,1)); pair.addView(disable,new LinearLayout.LayoutParams(0,-2,1)); actions.addView(pair); gap(actions,8);
        Button scan=button("Refresh mod list",0xFF565D91,()->refresh()); actions.addView(scan,new LinearLayout.LayoutParams(-1,-2)); gap(actions,8);
        Button rpf=button("Open RPF Viewer (read-only)",0xFF565D91,()->pickRpf()); actions.addView(rpf,new LinearLayout.LayoutParams(-1,-2)); gap(actions,8); Button trainer=button("Open GTA V Trainer (Phase 1)",0xFF7A5BA7,()->startActivity(new Intent(this, TrainerActivity.class))); actions.addView(trainer,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout rpfCard=card(); rpfCard.addView(text("RPF ARCHIVE INSPECTOR",12,0xFFBFC8E8)); gap(rpfCard,8); backupRpfButton=button("Create verified backup copy",0xFF477E78,()->createRpfBackup()); backupRpfButton.setEnabled(false); rpfCard.addView(backupRpfButton,new LinearLayout.LayoutParams(-1,-2)); gap(rpfCard,8); Button manifest=button("Export RPF build manifest (preview)",0xFF477FAD,()->createBuildManifest()); rpfCard.addView(manifest,new LinearLayout.LayoutParams(-1,-2)); gap(rpfCard,8); rpfSummary=text("No RPF archive opened. Viewer currently supports unencrypted RPF7 / OPEN tables.",13,0xFFEAF0FF); rpfCard.addView(rpfSummary); gap(rpfCard,8); rpfList=new LinearLayout(this); rpfList.setOrientation(LinearLayout.VERTICAL); rpfCard.addView(rpfList);
        LinearLayout list=card(); list.addView(text("MOD FILES",12,0xFFBFC8E8)); gap(list,8); modList=new LinearLayout(this); modList.setOrientation(LinearLayout.VERTICAL); list.addView(modList);
        LinearLayout log=card(); log.addView(text("ACTIVITY LOG",12,0xFFBFC8E8)); gap(log,8); logText=text("Waiting for actions...",13,0xFF8FE6C7); logBox=log; log.addView(logText);
        log("App ready. SAF workspace + Shizuku permission status available.");
    }
    private void pickFolder() { Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE); i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION); startActivityForResult(i,PICK_FOLDER); }
    private void pickRpf() { Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT); i.setType("*/*"); i.addCategory(Intent.CATEGORY_OPENABLE); startActivityForResult(i,PICK_RPF); }
    private void pickFile() { if(root==null){toast("Select a mod workspace folder first.");return;} Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT); i.setType("*/*"); i.addCategory(Intent.CATEGORY_OPENABLE); startActivityForResult(i,PICK_FILE); }
    @Override protected void onActivityResult(int req,int res,@Nullable Intent data){ super.onActivityResult(req,res,data); if(res!=Activity.RESULT_OK||data==null||data.getData()==null)return; Uri u=data.getData();
        if(req==PICK_FOLDER){ final int flags=data.getFlags()&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION); getContentResolver().takePersistableUriPermission(u,flags); rootUri=u; getPreferences(0).edit().putString("tree",u.toString()).apply(); attachFolder(u); refresh(); log("Folder permission saved."); }
        else if(req==PICK_FILE){ importFile(u); }
        else if(req==PICK_RPF){ selectedRpfUri=u; selectedRpfName=queryDisplayName(u); if(backupRpfButton!=null)backupRpfButton.setEnabled(true); openRpfUri(u); }
        else if(req==PICK_BACKUP){ backupRpfTo(u); }
        else if(req==PICK_RESOURCE_CANDIDATE){ pendingCandidateUri=u; inspectResourceCandidate(u); }
        else if(req==PICK_STAGE_DESTINATION){ stageCandidateTo(u); }
        else if(req==PICK_BUILD_MANIFEST){ exportBuildManifest(u); }
    }

    private String queryDisplayName(Uri uri) {
        String name = "selected.rpf";
        try (android.database.Cursor c = getContentResolver().query(uri, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) { String value = c.getString(0); if (value != null && !value.trim().isEmpty()) name = value; }
        } catch (Exception ignored) { }
        return name;
    }

    private void createRpfBackup() {
        if (selectedRpfUri == null) { toast("Open an RPF archive first."); return; }
        String name = selectedRpfName.endsWith(".rpf") ? selectedRpfName.substring(0, selectedRpfName.length()-4) + ".backup.rpf" : selectedRpfName + ".backup.rpf";
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("application/octet-stream");
        i.putExtra(Intent.EXTRA_TITLE, name);
        startActivityForResult(i, PICK_BACKUP);
    }

    private void backupRpfTo(Uri destination) {
        final Uri source = selectedRpfUri;
        if (source == null) { toast("No source archive selected."); return; }
        toast("Creating and verifying backup…");
        new Thread(() -> {
            try {
                java.security.MessageDigest sourceDigest = java.security.MessageDigest.getInstance("SHA-256");
                long sourceBytes = 0;
                try (InputStream in = getContentResolver().openInputStream(source); OutputStream out = getContentResolver().openOutputStream(destination, "w")) {
                    if (in == null || out == null) throw new java.io.IOException("Cannot open source or destination");
                    byte[] buffer = new byte[128 * 1024]; int n;
                    while ((n = in.read(buffer)) != -1) { out.write(buffer, 0, n); sourceDigest.update(buffer, 0, n); sourceBytes += n; }
                    out.flush();
                }
                java.security.MessageDigest backupDigest = java.security.MessageDigest.getInstance("SHA-256");
                long backupBytes = 0;
                try (InputStream in = getContentResolver().openInputStream(destination)) {
                    if (in == null) throw new java.io.IOException("Cannot reopen backup for verification");
                    byte[] buffer = new byte[128 * 1024]; int n;
                    while ((n = in.read(buffer)) != -1) { backupDigest.update(buffer, 0, n); backupBytes += n; }
                }
                String a = hex(sourceDigest.digest()), b = hex(backupDigest.digest());
                boolean ok = sourceBytes == backupBytes && a.equals(b);
                final long copied = backupBytes; final String hash = b;
                runOnUiThread(() -> {
                    if (ok) { toast("Backup verified successfully."); log("RPF backup verified · " + copied + " bytes · SHA-256 " + hash); }
                    else { toast("Backup verification FAILED. Do not use this copy."); log("WARNING: RPF backup verification failed (size/hash mismatch)."); }
                });
            } catch (Exception e) { runOnUiThread(() -> { toast("Backup failed: " + e.getMessage()); log("Backup failed: " + e.getMessage()); }); }
        }, "rpf-backup").start();
    }

    private String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) out.append(String.format(java.util.Locale.US, "%02x", value & 0xff));
        return out.toString();
    }

    private void openRpfUri(Uri uri) {
        toast("Reading RPF archive…");
        new Thread(() -> {
            try {
                File local = new File(getCacheDir(), "selected_" + System.currentTimeMillis() + ".rpf");
                try (InputStream in = getContentResolver().openInputStream(uri);
                     FileOutputStream fos = new FileOutputStream(local);
                     BufferedOutputStream out = new BufferedOutputStream(fos)) {
                    if (in == null) throw new Exception("Cannot open selected file");
                    byte[] b = new byte[64 * 1024]; int n; long total = 0;
                    while ((n = in.read(b)) != -1) { total += n; if (total > 600L * 1024L * 1024L) throw new Exception("Archive exceeds 600 MiB import limit"); out.write(b, 0, n); }
                }
                Rpf7Reader reader = Rpf7Reader.open(local);
                runOnUiThread(() -> renderRpf(reader, "Selected archive"));
            } catch (Exception e) {
                runOnUiThread(() -> { toast("RPF open failed: " + e.getMessage()); if (rpfSummary != null) rpfSummary.setText("Could not open archive: " + e.getMessage()); });
            }
        }, "rpf-open").start();
    }

    private void renderRpf(Rpf7Reader reader, String title) {
        activeReader = reader;
        if (rpfList == null || rpfSummary == null) return;
        rpfList.removeAllViews();
        String encryption = reader.getEncryption() == 0x4E45504FL ? "OPEN (unencrypted TOC)" : "NONE";
        rpfSummary.setText(title + "\nFormat: RPF7\nTOC entries: " + reader.getEntryCount() +
                "\nVisible items: " + reader.getEntries().size() + "\nTOC: " + encryption +
                "\nRead-only mode: source archive is not modified.");
        for (Rpf7Reader.Entry entry : reader.getEntries()) {
            LinearLayout row = new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(0, dp(5), 0, dp(5));
            String detail = entry.isDirectory() ? "Folder" : entry.type + " · " + humanSize(entry.unpackedSize >= 0 ? entry.unpackedSize : entry.storedSize);
            TextView label = text(entry.path + "\n" + detail, 12, 0xFFF1F3FF);
            row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
            if (entry.isRpf() && "BIN".equals(entry.type)) {
                Button open = button("Open", 0xFF477FAD, () -> openNestedRpf(reader, entry));
                row.addView(open);
            } else if ("RSC".equals(entry.type)) {
                Button inspect = button("Check", 0xFF477E78, () -> {
                    pendingResourcePath = entry.path;
                    pickResourceCandidate(entry.path);
                });
                row.addView(inspect);
            }
            rpfList.addView(row);
        }
        log("RPF inspected (read-only): " + reader.getArchive().getName() + " · " + reader.getEntryCount() + " entries");
    }



    /** Exports a deterministic inventory/plan for a future RPF writer. This does not build or modify an archive. */
    private void createBuildManifest() {
        if (activeReader == null) { toast("Open an RPF archive first."); return; }
        String base = selectedRpfName == null ? "rpf" : selectedRpfName.replaceAll("(?i)\\.rpf$", "");
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("text/csv");
        i.putExtra(Intent.EXTRA_TITLE, base + ".build-plan.csv");
        startActivityForResult(i, PICK_BUILD_MANIFEST);
    }

    private void exportBuildManifest(Uri destination) {
        final Rpf7Reader reader = activeReader;
        if (reader == null) { toast("No RPF inventory is available."); return; }
        new Thread(() -> {
            try (OutputStream out = getContentResolver().openOutputStream(destination, "w")) {
                if (out == null) throw new java.io.IOException("Cannot open manifest destination");
                StringBuilder csv = new StringBuilder();
                csv.append("path,type,entry_index,data_offset,stored_size,unpacked_size,encrypted,compressed,system_flags,graphics_flags\n");
                for (Rpf7Reader.Entry e : reader.getEntries()) {
                    csv.append(csvCell(e.path)).append(',').append(csvCell(e.type)).append(',')
                        .append(e.index).append(',').append(e.dataOffset).append(',')
                        .append(e.storedSize).append(',').append(e.unpackedSize).append(',')
                        .append(e.encryptionType != 0 ? "true" : "false").append(',')
                        .append(e.compressed ? "true" : "false").append(',')
                        .append(e.systemFlags).append(',').append(e.graphicsFlags).append('\n');
                }
                out.write(csv.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)); out.flush();
                runOnUiThread(() -> { toast("Build-plan manifest exported."); log("RPF inventory/build plan exported · " + reader.getEntries().size() + " rows. No archive was written."); });
            } catch (Exception e) { runOnUiThread(() -> { toast("Manifest export failed: " + e.getMessage()); log("Build-plan export failed: " + e.getMessage()); }); }
        }, "rpf-build-plan").start();
    }

    private String csvCell(String value) {
        String v = value == null ? "" : value;
        return "\"" + v.replace("\"", "\"\"") + "\"";
    }

    private void pickResourceCandidate(String targetPath) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType("*/*"); i.addCategory(Intent.CATEGORY_OPENABLE);
        pendingResourcePath = targetPath;
        startActivityForResult(i, PICK_RESOURCE_CANDIDATE);
    }

    private void inspectResourceCandidate(Uri uri) {
        final String target = pendingResourcePath;
        final String candidateName = queryDisplayName(uri);
        new Thread(() -> {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) throw new java.io.IOException("Cannot open selected candidate");
                ResourceAssetInspector.Header header = ResourceAssetInspector.readRsc7Header(in);
                String targetExt = extension(target), candidateExt = extension(candidateName);
                boolean sameType = targetExt.equals(candidateExt) && ("yft".equals(targetExt) || "ytd".equals(targetExt));
                String report = "Target entry: " + target + "\nCandidate: " + candidateName +
                        "\nDetected type: " + ResourceAssetInspector.classify(candidateName) +
                        "\nExtension match: " + (sameType ? "YES" : "NO") +
                        "\n" + header.describe() +
                        "\n\nPreview only: no RPF bytes were changed or replaced.";
                runOnUiThread(() -> {
                    pendingCandidateName = candidateName;
                    android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this)
                            .setTitle("Resource candidate validation").setMessage(report)
                            .setPositiveButton("Stage verified copy", (d, which) -> createStageDestination(candidateName))
                            .setNegativeButton("Close", null).create();
                    dialog.setOnShowListener(v -> dialog.getButton(-1).setEnabled(sameType));
                    dialog.show();
                    log("Resource candidate checked: " + candidateName + " -> " + target + " · staging only");
                });
            } catch (Exception e) {
                runOnUiThread(() -> { toast("Candidate validation failed: " + e.getMessage()); log("Resource candidate rejected: " + e.getMessage()); });
            }
        }, "resource-candidate-check").start();
    }


    /** Exports a validated candidate as a separate staged file; it does not patch the RPF archive. */
    private void createStageDestination(String candidateName) {
        String base = candidateName == null ? "resource_candidate" : candidateName;
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/octet-stream");
        i.putExtra(Intent.EXTRA_TITLE, base + ".staged");
        startActivityForResult(i, PICK_STAGE_DESTINATION);
    }

    private void stageCandidateTo(Uri destination) {
        final Uri source = pendingCandidateUri;
        if (source == null || destination == null) { toast("Candidate or destination is missing."); return; }
        toast("Writing staged candidate copy…");
        new Thread(() -> {
            java.security.MessageDigest srcDigest = null;
            java.security.MessageDigest dstDigest = null;
            long srcBytes = 0, dstBytes = 0;
            try {
                srcDigest = java.security.MessageDigest.getInstance("SHA-256");
                byte[] buffer = new byte[64 * 1024];
                try (InputStream in = getContentResolver().openInputStream(source);
                     OutputStream out = getContentResolver().openOutputStream(destination, "w")) {
                    if (in == null || out == null) throw new java.io.IOException("Cannot open source or staging destination");
                    int n;
                    while ((n = in.read(buffer)) != -1) { out.write(buffer, 0, n); srcDigest.update(buffer, 0, n); srcBytes += n; }
                    out.flush();
                }
                dstDigest = java.security.MessageDigest.getInstance("SHA-256");
                try (InputStream verify = getContentResolver().openInputStream(destination)) {
                    if (verify == null) throw new java.io.IOException("Cannot reopen staged copy for verification");
                    int n;
                    while ((n = verify.read(buffer)) != -1) { dstDigest.update(buffer, 0, n); dstBytes += n; }
                }
                String a = hex(srcDigest.digest()), b = hex(dstDigest.digest());
                boolean ok = srcBytes == dstBytes && a.equals(b);
                final long bytes = dstBytes;
                runOnUiThread(() -> {
                    if (ok) { toast("Staged copy verified. Original RPF unchanged."); log("Replacement candidate staged and SHA-256 verified · " + bytes + " bytes · " + pendingCandidateName); }
                    else { toast("Staged copy verification FAILED."); log("WARNING: staged candidate verification failed; do not use it."); }
                });
            } catch (Exception e) {
                runOnUiThread(() -> { toast("Staging failed: " + e.getMessage()); log("Candidate staging failed: " + e.getMessage()); });
            }
        }, "rpf-replacement-stage").start();
    }

    private String extension(String name) {
        if (name == null) return "";
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(java.util.Locale.ROOT);
    }

    private void openNestedRpf(Rpf7Reader parent, Rpf7Reader.Entry entry) {
        toast("Extracting nested archive to temporary cache…");
        new Thread(() -> {
            try {
                File nested = new File(getCacheDir(), "nested_" + System.currentTimeMillis() + ".rpf");
                parent.extractBinaryTo(nested, entry);
                Rpf7Reader child = Rpf7Reader.open(nested);
                runOnUiThread(() -> renderRpf(child, "Nested: " + entry.path));
            } catch (Exception e) {
                runOnUiThread(() -> toast("Nested RPF could not be opened: " + e.getMessage()));
            }
        }, "rpf-nested").start();
    }

    private String humanSize(long bytes) {
        if (bytes < 0) return "size unavailable";
        if (bytes >= 1024L * 1024L) return String.format(java.util.Locale.US, "%.2f MiB", bytes / 1048576.0);
        if (bytes >= 1024L) return String.format(java.util.Locale.US, "%.1f KiB", bytes / 1024.0);
        return bytes + " B";
    }

    private void attachFolder(Uri u){ root=DocumentFile.fromTreeUri(this,u); if(root==null)return; enabledDir=root.findFile("OpenIV_Mods_Enabled"); if(enabledDir==null)enabledDir=root.createDirectory("OpenIV_Mods_Enabled"); disabledDir=root.findFile("OpenIV_Mods_Disabled"); if(disabledDir==null)disabledDir=root.createDirectory("OpenIV_Mods_Disabled"); }
    private void importFile(Uri u){ try { String name="mod_"+System.currentTimeMillis()+".bin"; android.database.Cursor c=getContentResolver().query(u,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null); if(c!=null){if(c.moveToFirst())name=c.getString(0);c.close();} DocumentFile dest=enabledDir.createFile("application/octet-stream",name); if(dest==null)throw new Exception("Cannot create destination file"); try(InputStream in=getContentResolver().openInputStream(u); OutputStream out=getContentResolver().openOutputStream(dest.getUri())){byte[] b=new byte[8192];int n;while((n=in.read(b))>0)out.write(b,0,n);} log("Imported: "+name); refresh(); }catch(Exception e){toast("Import failed: "+e.getMessage());log("Import failed: "+e.getMessage());} }
    private void move(DocumentFile src, DocumentFile destDir){ try { DocumentFile dest=destDir.createFile("application/octet-stream",src.getName()); if(dest==null)throw new Exception("Destination create failed"); try(InputStream in=getContentResolver().openInputStream(src.getUri());OutputStream out=getContentResolver().openOutputStream(dest.getUri())){byte[] b=new byte[8192];int n;while((n=in.read(b))>0)out.write(b,0,n);} if(!src.delete()) { dest.delete(); throw new Exception("Original could not be removed; copy rolled back"); } log("Moved: "+src.getName()); }catch(Exception e){toast("Could not toggle "+src.getName()+": "+e.getMessage());} }
    private void setAll(boolean on){if(enabledDir==null||disabledDir==null){toast("Select a mod workspace folder first.");return;} DocumentFile from=on?disabledDir:enabledDir,to=on?enabledDir:disabledDir; for(DocumentFile f:from.listFiles())if(f.isFile())move(f,to);refresh();}
    private String getGameInstallStatus(){
        try {
            android.content.pm.PackageInfo info = getPackageManager().getPackageInfo(GAME_PACKAGE, 0);
            String version = info.versionName == null ? "unknown" : info.versionName;
            boolean known = false;
            for (String supported : SUPPORTED_GAME_VERSIONS) if (supported.equals(version)) known = true;
            return "GTA V Fuzzy     Installed (v" + version + (known ? "; supported target" : "; unverified build") + ")";
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return "GTA V Fuzzy     Not installed / not visible";
        }
    }

    private void requestShizuku() {
        try {
            if (!Shizuku.pingBinder()) {
                toast("Shizuku service is not running. Start Shizuku first.");
                refreshShizuku();
                return;
            }
            if (Shizuku.isPreV11()) {
                toast("This Shizuku version is too old. Update Shizuku API service.");
                return;
            }
            if (Shizuku.checkSelfPermission() == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                toast("Shizuku permission is already granted.");
                refreshShizuku();
            } else {
                Shizuku.requestPermission(SHIZUKU_REQUEST_CODE);
            }
        } catch (Throwable e) {
            toast("Shizuku unavailable: " + e.getClass().getSimpleName());
            refreshShizuku();
        }
    }

    private void refreshShizuku() {
        if (shizukuStatus == null) return;
        try {
            if (!Shizuku.pingBinder()) {
                shizukuStatus.setText("Shizuku     Service not running");
                shizukuStatus.setTextColor(0xFFFFD18A);
            } else if (Shizuku.isPreV11()) {
                shizukuStatus.setText("Shizuku     Unsupported old service version");
                shizukuStatus.setTextColor(0xFFFFD18A);
            } else if (Shizuku.checkSelfPermission() == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                shizukuStatus.setText("Shizuku     Connected · permission granted");
                shizukuStatus.setTextColor(0xFF72E0B8);
            } else {
                shizukuStatus.setText("Shizuku     Connected · permission not granted");
                shizukuStatus.setTextColor(0xFFFFD18A);
            }
        } catch (Throwable e) {
            shizukuStatus.setText("Shizuku     Not available");
            shizukuStatus.setTextColor(0xFFFFD18A);
        }
    }
    private void refresh(){if(gameStatus==null)return; gameInstallStatus.setText(getGameInstallStatus()); gameStatus.setText("Mods folder     "+(root==null?"Not selected":root.getName())); if(modList!=null){modList.removeAllViews(); if(root==null){modList.addView(text("Choose a dedicated mod workspace folder. Game loading path is not yet verified.",13,0xFFEAF0FF));modsStatus.setText("Mods     Not scanned");return;} int a=enabledDir==null?0:enabledDir.listFiles().length, d=disabledDir==null?0:disabledDir.listFiles().length; modsStatus.setText("Mods     "+a+" enabled / "+d+" disabled"); addFiles(enabledDir,true);addFiles(disabledDir,false); if(a+d==0)modList.addView(text("No mod files yet. Import a file to start.",13,0xFFEAF0FF));}}
    private void addFiles(DocumentFile dir,boolean enabled){if(dir==null)return;for(DocumentFile f:dir.listFiles()){if(!f.isFile())continue;LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(0,dp(5),0,dp(5));TextView name=text(f.getName()+"\n"+(enabled?"Enabled":"Disabled"),13,0xFFF1F3FF);row.addView(name,new LinearLayout.LayoutParams(0,-2,1));Button toggle=button(enabled?"Disable":"Enable",enabled?0xFF846B62:0xFF477E78,()->{move(f,enabled?disabledDir:enabledDir);refresh();});row.addView(toggle);modList.addView(row);}}
    private void log(String s){logs.add(0,s);if(logText!=null){StringBuilder b=new StringBuilder();for(int i=0;i<Math.min(8,logs.size());i++)b.append("• ").append(logs.get(i)).append('\n');logText.setText(b.toString());}}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
}
