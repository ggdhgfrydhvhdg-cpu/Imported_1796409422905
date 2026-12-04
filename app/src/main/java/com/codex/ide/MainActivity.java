package com.codex.ide;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.util.Base64;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import org.json.*;
import java.net.*;

public class MainActivity extends Activity {
    final int BG=Color.rgb(12,16,25), PANEL=Color.rgb(22,28,41), ACCENT=Color.rgb(59,130,246);
    LinearLayout root, body;
    File workspace, currentProject, currentFile;
    EditText editor;
    String activeTab="projects";
    String currentGhUser="", currentGhToken="";
    ImageView projectIconPreview;
    int selectedTargetApi=35;

    Handler ghHandler=new Handler(Looper.getMainLooper());
    String ghDeviceCode="";
    long ghExpiresAt=0;
    AlertDialog ghDialog;
    volatile boolean ghRequestInFlight=false;
    Runnable ghPollRunnable;

    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        workspace=new File(getExternalFilesDir(null),"projects"); workspace.mkdirs();
        loadAccount();
        if(currentGhToken.isEmpty()) showLogin(); else showShell();
    }

    void loadAccount() {
        try {
            File f = new File(getExternalFilesDir(null), ".auth_cache.dat");
            if(f.exists()) {
                String data = read(f).trim();
                String[] parts = data.split("\\|");
                if(parts.length == 2) { currentGhToken = parts[0]; currentGhUser = parts[1]; }
            }
        } catch(Exception e) {}
    }

    void saveAccount(String token, String user) {
        try {
            write(new File(getExternalFilesDir(null), ".auth_cache.dat"), token + "|" + user);
            currentGhToken = token; currentGhUser = user;
        } catch(Exception e) {}
    }

    void clearAccount() {
        try {
            File f = new File(getExternalFilesDir(null), ".auth_cache.dat");
            if(f.exists()) f.delete();
            currentGhToken = ""; currentGhUser = "";
        } catch(Exception e) {}
    }

    int dp(float v){return (int)(v*getResources().getDisplayMetrics().density);}
    TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);return t;}
    GradientDrawable bg(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(0);l.setGravity(Gravity.CENTER_VERTICAL);return l;}

    void showLogin(){
        root=column();root.setBackgroundColor(BG);setContentView(root);
        LinearLayout header=row();header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(dp(22),dp(22),dp(22),dp(22));
        TextView brand=text("Codex SAS",22,Color.WHITE);brand.setTypeface(null,Typeface.BOLD);brand.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        header.addView(brand,new LinearLayout.LayoutParams(0,-2,1));root.addView(header);
        
        ScrollView scroll=new ScrollView(this);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout holder=column();holder.setGravity(Gravity.CENTER_HORIZONTAL);holder.setPadding(dp(22),dp(42),dp(22),dp(35));scroll.addView(holder);
        LinearLayout card=column();card.setGravity(Gravity.CENTER_HORIZONTAL);card.setPadding(dp(22),dp(30),dp(22),dp(28));
        GradientDrawable stroke=bg(PANEL,24);stroke.setStroke(dp(1),0xff34435f);card.setBackground(stroke);
        holder.addView(card,new LinearLayout.LayoutParams(-1,-2));

        TextView name=text("Codex SAS",29,Color.WHITE);name.setTypeface(null,Typeface.BOLD);name.setGravity(Gravity.CENTER);card.addView(name);
        TextView desc=text("سجّل الدخول بحسابك في GitHub لبناء تطبيقاتك مباشرة من هاتفك.",15,0xff9ca8bb);
        desc.setGravity(Gravity.CENTER);desc.setPadding(0,dp(22),0,dp(28));card.addView(desc);

        TextView login=text("تسجيل الدخول بحساب GitHub",17,Color.WHITE);
        login.setGravity(Gravity.CENTER);
        GradientDrawable lg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xff76aaff, 0xff4385f5});
        lg.setCornerRadius(dp(16)); login.setBackground(lg);
        login.setOnClickListener(v -> startGitHubLogin());
        card.addView(login, new LinearLayout.LayoutParams(-1, dp(62)));
    }

    void showShell(){
        root=column();root.setBackgroundColor(BG);setContentView(root);
        LinearLayout header=column();header.setPadding(dp(18),dp(18),dp(18),dp(12));header.setBackgroundColor(PANEL);
        LinearLayout h=row();
        LinearLayout titles=column();titles.addView(text("Codex SAS",22,Color.WHITE));titles.addView(text("@" + currentGhUser,11,0xffaab3c5));h.addView(titles,new LinearLayout.LayoutParams(0,-2,1));
        header.addView(h);root.addView(header);

        body=column();body.setPadding(dp(14),dp(14),dp(14),dp(12));root.addView(body,new LinearLayout.LayoutParams(-1,0,1));

        LinearLayout bottomNav = row();
        bottomNav.setGravity(Gravity.CENTER); bottomNav.setPadding(dp(10), dp(12), dp(10), dp(12));
        bottomNav.setBackgroundColor(Color.rgb(15, 23, 42));

        String[] tabs = {"مشاريعي", "إعدادات"};
        String[] tabKeys = {"projects", "settings"};

        for(int i = 0; i < tabs.length; i++){
            final String key = tabKeys[i];
            boolean active = activeTab.equals(key);
            int tint = active ? ACCENT : Color.rgb(148,163,184);
            TextView lbl = text(tabs[i], 16, tint);
            lbl.setGravity(Gravity.CENTER);
            lbl.setPadding(dp(10), dp(10), dp(10), dp(10));
            lbl.setOnClickListener(v -> { activeTab = key; showShell(); });
            bottomNav.addView(lbl, new LinearLayout.LayoutParams(0, -2, 1));
        }
        root.addView(bottomNav, new LinearLayout.LayoutParams(-1, -2));
        render();
    }

    void render(){
        body.removeAllViews();
        if(activeTab.equals("projects")) showProjects();
        else if(activeTab.equals("editor")) showEditor();
        else if(activeTab.equals("settings")) showSettings();
    }

    void showProjects(){
        body.addView(text("مشاريعي", 24, Color.WHITE));
        
        LinearLayout topActions = row(); topActions.setPadding(0, dp(15), 0, dp(15));
        TextView btnNew = text("+ مشروع جديد", 15, Color.WHITE);
        btnNew.setGravity(Gravity.CENTER); btnNew.setBackground(bg(ACCENT, 10));
        topActions.addView(btnNew, new LinearLayout.LayoutParams(0, dp(50), 1));
        btnNew.setOnClickListener(v -> newProjectDialog());

        TextView btnImport = text("استيراد ZIP", 15, Color.WHITE);
        btnImport.setGravity(Gravity.CENTER); GradientDrawable gb = bg(PANEL, 10); gb.setStroke(dp(1), Color.rgb(71,85,105));
        btnImport.setBackground(gb);
        topActions.addView(btnImport, new LinearLayout.LayoutParams(0, dp(50), 1));
        btnImport.setOnClickListener(v -> pickZip());
        body.addView(topActions);

        File[] dirs = workspace.listFiles(File::isDirectory);
        if(dirs == null || dirs.length == 0){ empty("لا توجد مشاريع", "اضغط + مشروع جديد"); return; }
        Arrays.sort(dirs, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));

        ScrollView scroll = new ScrollView(this); LinearLayout list = column();
        scroll.addView(list); body.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        for(File f : dirs){
            LinearLayout card = row(); card.setPadding(dp(16), dp(16), dp(16), dp(16));
            GradientDrawable cardBg = bg(PANEL, 16); cardBg.setStroke(dp(1), Color.rgb(51, 65, 85)); card.setBackground(cardBg);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2); cp.bottomMargin = dp(12); list.addView(card, cp);

            LinearLayout textCol = column();
            textCol.addView(text(f.getName(), 18, Color.WHITE));
            textCol.addView(text("Android / Multi-Lang", 12, Color.rgb(148, 163, 184)));
            card.addView(textCol, new LinearLayout.LayoutParams(0, -2, 1));

            TextView icon = text(String.valueOf(f.getName().toUpperCase().charAt(0)), 22, Color.WHITE);
            icon.setGravity(Gravity.CENTER); GradientDrawable ibg = new GradientDrawable(); ibg.setShape(GradientDrawable.OVAL); ibg.setColor(ACCENT); icon.setBackground(ibg);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(55), dp(55)); ilp.setMargins(dp(10),0,0,0); card.addView(icon, ilp);

            card.setOnClickListener(v -> { currentProject = f; currentFile = findFirst(f); activeTab = "editor"; render(); });
            card.setOnLongClickListener(v -> { showProjectOptions(f); return true; });
        }
    }

    void showProjectOptions(File projectDir) {
        String[] options = {"فتح المشروع", "حذف المشروع"};
        new AlertDialog.Builder(this).setTitle(projectDir.getName()).setItems(options, (d, w) -> {
            if(w == 0) { currentProject = projectDir; currentFile = findFirst(projectDir); activeTab = "editor"; render(); }
            else if(w == 1) { new AlertDialog.Builder(this).setTitle("حذف").setMessage("هل أنت متأكد؟").setPositiveButton("نعم", (dd, ww) -> { deleteRecursive(projectDir); render(); }).show(); }
        }).show();
    }

    void deleteRecursive(File fileOrDirectory) {
        if (fileOrDirectory.isDirectory()) { File[] children = fileOrDirectory.listFiles(); if (children != null) for (File child : children) deleteRecursive(child); }
        fileOrDirectory.delete();
    }

    void showSettings(){
        body.addView(text("الإعدادات", 24, Color.WHITE));
        LinearLayout card = column(); card.setPadding(dp(16), dp(16), dp(16), dp(16)); card.setBackground(bg(PANEL, 14));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2); cp.topMargin = dp(16); body.addView(card, cp);
        
        card.addView(text("حساب GitHub", 17, Color.WHITE));
        card.addView(text("متصل باسم: @" + currentGhUser, 13, 0xffaab3c5));
        
        TextView logout = text("فصل الحساب", 15, Color.WHITE); logout.setGravity(Gravity.CENTER); logout.setBackground(bg(Color.RED, 10)); logout.setPadding(dp(12),dp(12),dp(12),dp(12));
        logout.setOnClickListener(v -> { clearAccount(); showLogin(); });
        card.addView(logout);
    }

    void empty(String a,String b){
        LinearLayout box=column(); box.setGravity(Gravity.CENTER); box.setPadding(dp(20),dp(45),dp(20),dp(20));
        box.addView(text(a,17,Color.WHITE)); box.addView(text(b,12,0xff9ba7bb)); body.addView(box);
    }

    void newProjectDialog(){
        EditText name=new EditText(this); name.setHint("ProjectName");
        new AlertDialog.Builder(this).setTitle("إنشاء مشروع").setView(name).setPositiveButton("إنشاء",(d,w)->{
            String n=name.getText().toString().trim().replaceAll("[^A-Za-z0-9_-]","_");
            if(n.isEmpty()) n="NewProject";
            File f=new File(workspace,n); f.mkdirs();
            currentProject=f; createBaseProjectFiles(f); activeTab="editor"; render();
        }).show();
    }

    // دالة إنشاء مشروع جاهز مع ملفات لغة واحدة
    void createBaseProjectFiles(File f) {
        try {
            String name=f.getName(); String pkg="com.codexsas."+name.toLowerCase().replaceAll("[^a-z0-9]","");
            String[] folders={"app/src/main/java/"+pkg.replace('.','/'),"app/src/main/res/drawable","app/src/main/res/mipmap-hdpi","app/src/main/res/mipmap-mdpi","app/src/main/res/mipmap-xhdpi","app/src/main/res/mipmap-xxhdpi","app/src/main/res/mipmap-xxxhdpi","app/src/main/res/mipmap-anydpi-v26","app/src/main/res/layout","app/src/main/res/values","app/src/main/res/xml","app/src/main/assets","app/src/test/java/"+pkg.replace('.','/'),"gradle/wrapper",".github/workflows"};
            for(String path:folders)new File(f,path).mkdirs();
            createDefaultProjectIcon(f);
            write(new File(f,"settings.gradle"),"pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }\ndependencyResolutionManagement { repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS); repositories { google(); mavenCentral() } }\nrootProject.name = \""+name+"\"\ninclude ':app'\n");
            write(new File(f,"build.gradle"),"plugins { id 'com.android.application' version '8.7.3' apply false }\n");
            write(new File(f,"gradle.properties"),"org.gradle.jvmargs=-Xmx2g -Dfile.encoding=UTF-8\nandroid.useAndroidX=true\n");
            write(new File(f,"gradle/wrapper/gradle-wrapper.properties"),"distributionBase=GRADLE_USER_HOME\ndistributionPath=wrapper/dists\ndistributionUrl=https\\://services.gradle.org/distributions/gradle-8.9-bin.zip\nzipStoreBase=GRADLE_USER_HOME\nzipStorePath=wrapper/dists\n");
            write(new File(f,"app/build.gradle"),"plugins { id 'com.android.application' }\nandroid { namespace '"+pkg+"'; compileSdk 35; defaultConfig { applicationId '"+pkg+"'; minSdk 23; targetSdk 35; versionCode 1; versionName '1.0.0' } }\n");
            write(new File(f,"app/src/main/AndroidManifest.xml"),"<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\"><application android:label=\""+name+"\" android:icon=\"@mipmap/ic_launcher\" android:theme=\"@android:style/Theme.Material.Light.NoActionBar\"><activity android:name=\".MainActivity\" android:exported=\"true\"><intent-filter><action android:name=\"android.intent.action.MAIN\"/><category android:name=\"android.intent.category.LAUNCHER\"/></intent-filter></activity></application></manifest>");
            write(new File(f,"app/src/main/res/values/strings.xml"),"<resources><string name=\"app_name\">"+name+"</string></resources>");
            write(new File(f,"app/src/main/res/values/colors.xml"),"<resources><color name=\"colorPrimary\">#2563EB</color><color name=\"colorPrimaryDark\">#1E3A8A</color><color name=\"colorAccent\">#06B6D4</color><color name=\"ic_launcher_background\">#080018</color></resources>");
            write(new File(f,"app/src/main/res/values/styles.xml"),"<resources><style name=\"AppTheme\" parent=\"android:style/Theme.Material.Light.NoActionBar\"><item name=\"android:fontFamily\">sans</item><item name=\"android:colorAccent\">#2563EB</item></style></resources>");
            write(new File(f,"app/src/main/java/"+pkg.replace('.','/')+"/MainActivity.java"),"package "+pkg+";\n\nimport android.app.Activity;import android.os.Bundle;import android.widget.TextView;import android.view.Gravity;\npublic class MainActivity extends Activity { @Override public void onCreate(Bundle b){super.onCreate(b);TextView t=new TextView(this);t.setText(\""+name+"\");t.setTextSize(28);t.setGravity(Gravity.CENTER);setContentView(t);} }\n");
            write(new File(f,".github/workflows/build.yml"),"name: Android APK\non: [push, workflow_dispatch]\njobs:\n  build:\n    runs-on: ubuntu-latest\n    steps:\n      - uses: actions/checkout@v4\n      - uses: actions/setup-java@v4\n        with:\n          distribution: temurin\n          java-version: '17'\n      - uses: android-actions/setup-android@v3\n      - name: Build APK\n        run: gradle --no-daemon :app:assembleDebug\n      - uses: actions/upload-artifact@v4\n        with:\n          name: app-debug\n          path: app/build/outputs/apk/debug/app-debug.apk\n");
            saveMeta("app_name",name);saveMeta("package",pkg);saveMeta("version_name","1.0.0");saveMeta("version_code","1");saveMeta("target_api","35");
            currentFile=new File(f,"app/src/main/java/"+pkg.replace('.','/')+"/MainActivity.java");
        }catch(Exception e){toast("تعذر إنشاء المشروع: "+e.getMessage());}
    }

    void createDefaultProjectIcon(File project){
        try{
            Bitmap source=BitmapFactory.decodeResource(getResources(),R.mipmap.ic_launcher); if(source==null)return;
            int[] sizes={48,72,96,144,192}; String[] dirs={"mipmap-mdpi","mipmap-hdpi","mipmap-xhdpi","mipmap-xxhdpi","mipmap-xxxhdpi"};
            for(int i=0;i<sizes.length;i++){File out=new File(project,"app/src/main/res/"+dirs[i]+"/ic_launcher.png");out.getParentFile().mkdirs();Bitmap b=Bitmap.createScaledBitmap(source,sizes[i],sizes[i],true);FileOutputStream o=new FileOutputStream(out);b.compress(Bitmap.CompressFormat.PNG,100,o);o.close();b.recycle();}
            File fg=new File(project,"app/src/main/res/drawable/ic_launcher_foreground.png");fg.getParentFile().mkdirs();Bitmap b=Bitmap.createScaledBitmap(source,432,432,true);FileOutputStream o=new FileOutputStream(fg);b.compress(Bitmap.CompressFormat.PNG,100,o);o.close();b.recycle();source.recycle();
            write(new File(project,"app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml"),"<adaptive-icon xmlns:android=\"http://schemas.android.com/apk/res/android\"><background android:drawable=\"@color/ic_launcher_background\"/><foreground android:drawable=\"@drawable/ic_launcher_foreground\"/></adaptive-icon>");
        }catch(Exception ignored){}
    }

    File findFirst(File dir){
        File[] fs=dir.listFiles(); if(fs==null)return null;
        for(File f:fs)if(f.isDirectory() && f.getName().equals("app")){File main=findNamed(f,"MainActivity.java");if(main!=null)return main;}
        File main=findNamed(dir,"MainActivity.java"); if(main!=null)return main;
        Arrays.sort(fs); for(File f:fs){if(f.isFile())return f;File x=findFirst(f);if(x!=null)return x;} return null;
    }
    File findNamed(File dir,String name){File[] fs=dir.listFiles();if(fs==null)return null;for(File f:fs){if(f.isFile()&&f.getName().equals(name))return f;if(f.isDirectory()){File x=findNamed(f,name);if(x!=null)return x;}}return null;}

    void showEditor(){
        if(currentProject==null){ File[] ds=workspace.listFiles(File::isDirectory); if(ds!=null&&ds.length>0) currentProject=ds[0]; }
        if(currentProject==null){ activeTab="projects"; showShell(); return; }
        // المحرر صفحة مستقلة كاملة بلا شريط التنقل السفلي
        root=column(); root.setBackgroundColor(BG); setContentView(root);
        LinearLayout top=row(); top.setPadding(dp(12),dp(10),dp(12),dp(10)); top.setBackgroundColor(PANEL);
        TextView back=text("‹",30,Color.WHITE); back.setGravity(Gravity.CENTER); back.setOnClickListener(v->{saveCurrentQuiet();activeTab="projects";showShell();}); top.addView(back,new LinearLayout.LayoutParams(dp(42),dp(46)));
        LinearLayout heading=column(); heading.addView(text("Codex SAS",18,Color.WHITE)); heading.addView(text(currentProject.getName(),11,0xff9ca8bb)); top.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        TextView save=text("✓",22,0xff4ade80); save.setGravity(Gravity.CENTER); save.setOnClickListener(v->saveCurrent()); top.addView(save,new LinearLayout.LayoutParams(dp(42),dp(46)));
        TextView menu=text("⋮",25,Color.WHITE); menu.setGravity(Gravity.CENTER); menu.setOnClickListener(v->showEditorOptions()); top.addView(menu,new LinearLayout.LayoutParams(dp(38),dp(46))); root.addView(top);

        LinearLayout fileHeader=row(); fileHeader.setPadding(dp(12),dp(8),dp(12),dp(8)); fileHeader.setBackgroundColor(0xff111827);
        fileHeader.addView(text("ملفات المشروع",13,0xff93c5fd),new LinearLayout.LayoutParams(0,-2,1));
        TextView add=text("＋",22,Color.WHITE); add.setOnClickListener(v->showEditorOptions()); fileHeader.addView(add); root.addView(fileHeader);
        ScrollView treeScroll=new ScrollView(this); LinearLayout tree=column(); tree.setPadding(dp(8),dp(5),dp(8),dp(5)); treeScroll.addView(tree);
        addTreeRows(currentProject, currentProject, tree, 0);
        root.addView(treeScroll,new LinearLayout.LayoutParams(-1,dp(175)));

        LinearLayout currentBar=row(); currentBar.setPadding(dp(12),dp(8),dp(12),dp(8)); currentBar.setBackgroundColor(0xff1e293b);
        currentBar.addView(text(currentFile==null?"اختر ملفاً":relativePath(currentProject,currentFile),12,Color.WHITE)); root.addView(currentBar);
        editor=new EditText(this); editor.setGravity(Gravity.TOP|Gravity.START); editor.setTextColor(0xffe5e7eb); editor.setTextSize(13); editor.setTypeface(Typeface.MONOSPACE); editor.setPadding(dp(14),dp(14),dp(14),dp(14)); editor.setBackgroundColor(0xff0b1220); editor.setSingleLine(false); editor.setHorizontallyScrolling(true);
        if(currentFile!=null && currentFile.isFile()){try{editor.setText(read(currentFile));}catch(Exception ignored){}}
        root.addView(editor,new LinearLayout.LayoutParams(-1,0,1));
        editor.addTextChangedListener(new android.text.TextWatcher(){ Handler h=new Handler(Looper.getMainLooper()); Runnable saveTask; public void beforeTextChanged(CharSequence s,int st,int c,int a){} public void onTextChanged(CharSequence s,int st,int before,int count){ if(currentFile==null)return; if(saveTask!=null)h.removeCallbacks(saveTask); saveTask=()->{try{write(currentFile,s.toString());}catch(Exception ignored){}}; h.postDelayed(saveTask,900); } public void afterTextChanged(android.text.Editable e){} });
    }
    void saveCurrentQuiet(){ if(currentFile!=null&&editor!=null)try{write(currentFile,editor.getText().toString());}catch(Exception ignored){} }
    String relativePath(File rootDir,File f){return rootDir.toURI().relativize(f.toURI()).getPath();}
    void addTreeRows(File base,File dir,LinearLayout list,int depth){
        File[] items=dir.listFiles(); if(items==null)return; Arrays.sort(items,(a,b)->{if(a.isDirectory()!=b.isDirectory())return a.isDirectory()?-1:1;return a.getName().compareToIgnoreCase(b.getName());});
        for(File f:items){ if(f.getName().equals(".git"))continue; TextView item=text((f.isDirectory()?"📁 ":"📄 ")+f.getName(),12,f.isDirectory()?0xff93c5fd:(f.equals(currentFile)?0xff4ade80:0xffd1d5db)); item.setPadding(dp(10+depth*13),dp(7),dp(8),dp(7)); list.addView(item); if(f.isDirectory())addTreeRows(base,f,list,depth+1); else item.setOnClickListener(v->{saveCurrentQuiet();currentFile=f;showEditor();}); }
    }

    void showEditorOptions() {
        String[] options = {"إعدادات المشروع", "بناء APK", "تصدير ZIP", "كل المشاريع", "إضافة ملف"};
        new AlertDialog.Builder(this).setTitle("خيارات").setItems(options, (dialog, which) -> {
            switch (which) {
                case 0: showProjectSettingsDialog(); break;
                case 1: showBuildScreen(); break;
                case 2: exportZip(currentProject); break;
                case 3: activeTab = "projects"; showShell(); break;
                case 4: addFileDialog(); break;
            }
        }).show();
    }

    void addFolderDialog() {
        EditText e = new EditText(this); e.setHint("app/src/main/res/layout");
        new AlertDialog.Builder(this).setTitle("إضافة مجلد").setView(e).setPositiveButton("إنشاء", (d,w) -> {
            File folder = new File(currentProject, e.getText().toString().trim()); folder.mkdirs(); toast("تم إنشاء المجلد");
        }).show();
    }

    void addFileDialog() {
        EditText e = new EditText(this); e.setHint("app/src/main/java/.../NewFile.java");
        new AlertDialog.Builder(this).setTitle("إضافة ملف").setView(e).setPositiveButton("إنشاء", (d,w) -> {
            File file = new File(currentProject, e.getText().toString().trim());
            try { file.getParentFile().mkdirs(); file.createNewFile(); currentFile = file; render(); } catch(Exception ex) {}
        }).show();
    }

    void showProjectSettingsDialog() {
        LinearLayout layout=column(); layout.setPadding(dp(18),dp(14),dp(18),dp(14));
        LinearLayout iconRow=row(); iconRow.setPadding(dp(10),dp(10),dp(10),dp(10)); iconRow.setBackground(bg(PANEL,16));
        projectIconPreview=new ImageView(this); projectIconPreview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(dp(76),dp(76)); ip.setMargins(dp(8),0,dp(14),0);
        File savedIcon=new File(currentProject,"app/src/main/res/mipmap-xxxhdpi/ic_launcher.png");
        if(savedIcon.exists()) projectIconPreview.setImageURI(Uri.fromFile(savedIcon));
        else projectIconPreview.setImageResource(android.R.drawable.sym_def_app_icon);
        iconRow.addView(projectIconPreview,ip);
        LinearLayout iconTexts=column(); iconTexts.addView(text("أيقونة التطبيق",16,Color.WHITE)); iconTexts.addView(text("ستظهر في متجر التطبيقات وعلى الهاتف",12,0xffaab3c5));
        iconRow.addView(iconTexts,new LinearLayout.LayoutParams(0,-2,1));
        TextView changeIcon=text("تغيير",14,Color.WHITE); changeIcon.setGravity(Gravity.CENTER); changeIcon.setPadding(dp(12),dp(10),dp(12),dp(10)); changeIcon.setBackground(bg(ACCENT,10));
        changeIcon.setOnClickListener(v->pickProjectIcon()); iconRow.addView(changeIcon); layout.addView(iconRow);

        EditText editName=new EditText(this); editName.setHint("اسم التطبيق"); editName.setText(projectMeta("app_name",currentProject.getName())); layout.addView(editName);
        EditText editPkg=new EditText(this); editPkg.setHint("اسم الحزمة مثل com.codexsas"); editPkg.setText(projectMeta("package", "com.codexsas."+currentProject.getName().toLowerCase().replaceAll("[^a-z0-9]",""))); layout.addView(editPkg);
        EditText versionName=new EditText(this); versionName.setHint("الإصدار مثل 1.0.0"); versionName.setText(projectMeta("version_name","1.0.0")); layout.addView(versionName);
        EditText versionCode=new EditText(this); versionCode.setHint("رقم الإصدار"); versionCode.setInputType(2); versionCode.setText(projectMeta("version_code","1")); layout.addView(versionCode);
        TextView api=text("Target API: Android "+apiLabel(projectMeta("target_api","35")),15,Color.WHITE); api.setPadding(dp(8),dp(14),dp(8),dp(14));
        api.setOnClickListener(v->showTargetApiDialog(api)); layout.addView(api);
        new AlertDialog.Builder(this).setTitle("إعدادات المشروع").setView(layout).setPositiveButton("حفظ",(d,w)->{
            try{String n=editName.getText().toString().trim();String pkg=editPkg.getText().toString().trim();String vn=versionName.getText().toString().trim();String vc=versionCode.getText().toString().trim();
                if(n.isEmpty()||!pkg.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+"))throw new Exception("تحقق من اسم التطبيق واسم الحزمة");
                int vcode=Math.max(1,Integer.parseInt(vc.isEmpty()?"1":vc)); String vname=vn.isEmpty()?"1.0.0":vn;
                saveMeta("app_name",n);saveMeta("package",pkg);saveMeta("version_name",vname);saveMeta("version_code",String.valueOf(vcode));
                File gradle=new File(currentProject,"app/build.gradle"); if(gradle.exists()){String g=read(gradle);g=g.replaceAll("namespace ['\"][^'\"]+['\"]","namespace '"+pkg+"'").replaceAll("applicationId ['\"][^'\"]+['\"]","applicationId '"+pkg+"'").replaceAll("versionCode [0-9]+","versionCode "+vcode).replaceAll("versionName ['\"][^'\"]+['\"]","versionName '"+vname+"'").replaceAll("targetSdk [0-9]+","targetSdk "+projectMeta("target_api","35"));write(gradle,g);}
                File manifest=new File(currentProject,"app/src/main/AndroidManifest.xml");if(manifest.exists()){String m=read(manifest).replaceAll("android:label=\"[^\"]*\"","android:label=\""+n+"\"");write(manifest,m);} toast("تم حفظ إعدادات المشروع ✓");
            }catch(Exception ex){toast("تعذر الحفظ: "+ex.getMessage());}
        }).setNegativeButton("إلغاء",null).show();
    }

    String apiLabel(String api){ switch(api){case "21":return "5.0 (API 21)";case "24":return "7.0 (API 24)";case "28":return "9 (API 28)";case "31":return "12 (API 31)";case "33":return "13 (API 33)";case "34":return "14 (API 34)";case "35":return "15 (API 35)";default:return "16 (API 36)";} }
    void showTargetApiDialog(TextView label){
        String[] names={"Android 5.0 (API 21)","Android 7.0 (API 24)","Android 9 (API 28)","Android 12 (API 31)","Android 13 (API 33)","Android 14 (API 34)","Android 15 (API 35)","Android 16 (API 36)"};
        String[] vals={"21","24","28","31","33","34","35","36"};
        new AlertDialog.Builder(this).setTitle("اختر Target API").setItems(names,(d,w)->{try{saveMeta("target_api",vals[w]);label.setText("Target API: Android "+apiLabel(vals[w]));}catch(Exception e){toast("تعذر حفظ API");}}).setNegativeButton("إلغاء",null).show();
    }
    void pickProjectIcon(){ Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,11); }
    void installProjectIcon(Uri uri){
        try{
            Bitmap source=BitmapFactory.decodeStream(getContentResolver().openInputStream(uri)); if(source==null)throw new Exception("الصورة غير صالحة");
            int side=Math.min(source.getWidth(),source.getHeight()); Bitmap square=Bitmap.createBitmap(source,(source.getWidth()-side)/2,(source.getHeight()-side)/2,side,side);
            int[] sizes={48,72,96,144,192}; String[] dirs={"mipmap-mdpi","mipmap-hdpi","mipmap-xhdpi","mipmap-xxhdpi","mipmap-xxxhdpi"};
            for(int k=0;k<sizes.length;k++){File out=new File(currentProject,"app/src/main/res/"+dirs[k]+"/ic_launcher.png");out.getParentFile().mkdirs();Bitmap scaled=Bitmap.createScaledBitmap(square,sizes[k],sizes[k],true);FileOutputStream fos=new FileOutputStream(out);scaled.compress(Bitmap.CompressFormat.PNG,100,fos);fos.close();if(scaled!=square)scaled.recycle();}
            File fg=new File(currentProject,"app/src/main/res/drawable/ic_launcher_foreground.png");fg.getParentFile().mkdirs();Bitmap foreground=Bitmap.createScaledBitmap(square,432,432,true);FileOutputStream fo=new FileOutputStream(fg);foreground.compress(Bitmap.CompressFormat.PNG,100,fo);fo.close();foreground.recycle();
            square.recycle();source.recycle(); saveMeta("custom_icon","true"); if(projectIconPreview!=null)projectIconPreview.setImageURI(Uri.fromFile(new File(currentProject,"app/src/main/res/mipmap-xxxhdpi/ic_launcher.png")));toast("تم حفظ أيقونة التطبيق داخل المشروع ✓");
        }catch(Exception e){toast("تعذر إضافة الأيقونة: "+e.getMessage());}
    }
    String projectMeta(String key,String def){try{Properties p=new Properties();File f=new File(currentProject,".codex-project.properties");if(f.exists())p.load(new FileInputStream(f));return p.getProperty(key,def);}catch(Exception e){return def;}}
    void saveMeta(String key,String value)throws Exception{Properties p=new Properties();File f=new File(currentProject,".codex-project.properties");if(f.exists())p.load(new FileInputStream(f));p.setProperty(key,value);FileOutputStream o=new FileOutputStream(f);p.store(o,"Codex SAS project settings");o.close();}

    void saveCurrent(){
        if(currentFile==null){ toast("اختر ملفاً أولاً"); return; }
        try { write(currentFile, editor.getText().toString()); toast("تم حفظ الملف ✓"); } catch(Exception e) {}
    }
    
    void toast(String s){ Toast.makeText(this,s,Toast.LENGTH_LONG).show(); }
    
    void write(File f, String s) throws Exception {
        if(f.getParentFile() != null) f.getParentFile().mkdirs();
        FileOutputStream o = new FileOutputStream(f); o.write(s.getBytes("UTF-8")); o.close();
    }
    String read(File f) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream(); FileInputStream in = new FileInputStream(f);
        byte[] b = new byte[8192]; int n; while((n = in.read(b)) > 0) o.write(b, 0, n);
        in.close(); return o.toString("UTF-8");
    }

    // ============ تسجيل الدخول ============
    void startGitHubLogin(){
        new Thread(()->{
            try{
                String body = "client_id=Ov23liGPo8PmbUT32PXE&scope=repo,workflow";
                String resp = postForm("https://github.com/login/device/code", body);
                JSONObject j = new JSONObject(resp);
                String deviceCode = j.getString("device_code");
                String userCode = j.getString("user_code");
                ghDeviceCode = deviceCode;
                ghExpiresAt = System.currentTimeMillis() + j.getInt("expires_in")*1000L;
                
                runOnUiThread(()->{
                    LinearLayout box = column(); box.setPadding(dp(20), dp(10), dp(20), dp(10));
                    box.addView(text("افتح GitHub وأدخل الرمز التالي:", 14, Color.WHITE));
                    TextView codeTv = text(userCode, 30, ACCENT); codeTv.setGravity(Gravity.CENTER); codeTv.setTypeface(null, Typeface.BOLD); codeTv.setPadding(0, dp(20), 0, dp(20)); box.addView(codeTv);
                    TextView copyBtn = text("نسخ الرمز", 14, Color.WHITE); copyBtn.setGravity(Gravity.CENTER); copyBtn.setBackground(bg(ACCENT, 8)); copyBtn.setPadding(dp(10), dp(10), dp(10), dp(10));
                    copyBtn.setOnClickListener(v -> {
                        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                        clipboard.setPrimaryClip(ClipData.newPlainText("GitHub Code", userCode));
                        toast("تم نسخ الرمز!");
                    });
                    box.addView(copyBtn);

                    ghDialog = new AlertDialog.Builder(MainActivity.this).setTitle("تسجيل الدخول").setView(box)
                        .setPositiveButton("فتح GitHub", (d,w) -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/login/device"))))
                        .setNegativeButton("إلغاء", (d,w) -> { ghDeviceCode=""; ghHandler.removeCallbacks(ghPollRunnable); }).show();
                });
                pollGitHubToken();
            }catch(Exception e){ runOnUiThread(()->toast("خطأ: "+e.getMessage())); }
        }).start();
    }

    void pollGitHubToken(){
        if(ghDeviceCode.isEmpty()) return;
        ghPollRunnable = () -> {
            if(ghDeviceCode.isEmpty() || System.currentTimeMillis() > ghExpiresAt) return;
            if(ghRequestInFlight) return;
            
            ghRequestInFlight = true;
            new Thread(()->{
                try{
                    String body = "client_id=Ov23liGPo8PmbUT32PXE&device_code="+ghDeviceCode+"&grant_type=urn:ietf:params:oauth:grant-type:device_code";
                    String resp = postForm("https://github.com/login/oauth/access_token", body);
                    JSONObject j = new JSONObject(resp);
                    
                    if(j.has("error")) {
                        String err = j.getString("error");
                        if(err.equals("authorization_pending")) {
                            ghRequestInFlight = false; ghHandler.postDelayed(ghPollRunnable, 5000); return;
                        } else if(err.equals("slow_down")) {
                            ghRequestInFlight = false; ghHandler.postDelayed(ghPollRunnable, 10000); return;
                        } else {
                            ghDeviceCode = ""; runOnUiThread(()->toast("فشل: " + err)); return;
                        }
                    }
                    
                    String token = j.optString("access_token");
                    if(!token.isEmpty()){
                        String userJson = githubRequestWithToken("GET", "https://api.github.com/user", null, token);
                        String username = new JSONObject(userJson).getString("login");
                        saveAccount(token, username);
                        ghDeviceCode = ""; ghRequestInFlight = false;
                        runOnUiThread(()->{ if(ghDialog!=null) ghDialog.dismiss(); showShell(); });
                        return;
                    }
                }catch(Exception e){ ghRequestInFlight = false; ghHandler.postDelayed(ghPollRunnable, 10000); }
            }).start();
        };
        ghHandler.postDelayed(ghPollRunnable, 5000);
    }

    String postForm(String urlStr, String body) throws Exception {
        URL url = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST"); conn.setDoOutput(true);
        conn.setRequestProperty("Accept", "application/json"); conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        OutputStream os = conn.getOutputStream(); os.write(body.getBytes("UTF-8")); os.close();
        InputStream in = conn.getInputStream(); ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[4096]; int n; while((n=in.read(buf))!=-1) b.write(buf,0,n);
        in.close(); return b.toString("UTF-8");
    }

    String githubRequestWithToken(String method, String urlStr, String body, String token) throws Exception {
        URL url = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod(method);
        conn.setRequestProperty("Authorization", "Bearer " + token);
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        conn.setRequestProperty("User-Agent", "CodexSAS-Android");
        if(body != null) { conn.setDoOutput(true); conn.setRequestProperty("Content-Type", "application/json"); OutputStream os = conn.getOutputStream(); os.write(body.getBytes("UTF-8")); os.close(); }
        InputStream in = conn.getInputStream(); ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[4096]; int n; while((n=in.read(buf))!=-1) b.write(buf,0,n);
        in.close(); return b.toString("UTF-8");
    }

    // ============ البناء الحقيقي ============
    void showBuildScreen() {
        LinearLayout buildLayout = column(); buildLayout.setBackgroundColor(Color.rgb(15,23,42));
        
        LinearLayout topLog = row(); topLog.setPadding(dp(10),dp(10),dp(10),dp(10)); topLog.setBackgroundColor(Color.rgb(30,41,59));
        topLog.addView(text("البناء - GitHub Actions", 16, Color.WHITE), new LinearLayout.LayoutParams(0,-2,1));
        TextView close = text("✕", 18, Color.WHITE); close.setOnClickListener(v -> render()); topLog.addView(close);
        buildLayout.addView(topLog);

        TextView logView = text("جاري الاتصال بـ GitHub...\n", 12, Color.rgb(16,185,129));
        logView.setTypeface(Typeface.MONOSPACE); logView.setPadding(dp(15), dp(15), dp(15), dp(15));
        ScrollView scroll = new ScrollView(this); scroll.addView(logView);
        buildLayout.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        TextView tvDownload = text("جاري تحميل APK...", 14, Color.WHITE); tvDownload.setVisibility(View.GONE);
        ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); progress.setMax(100); progress.setVisibility(View.GONE);
        buildLayout.addView(tvDownload); buildLayout.addView(progress, new LinearLayout.LayoutParams(-1, dp(10)));

        setContentView(buildLayout);
        
        new Thread(() -> {
            try {
                String repoName = currentProject.getName();
                runOnUiThread(() -> logView.append("-> تحضير المستودع: " + repoName + "\n"));
                createGitHubRepo(repoName);
                
                runOnUiThread(() -> logView.append("-> رفع الملفات (Push)...\n"));
                pushFilesToGitHub(currentProject, repoName);
                
                runOnUiThread(() -> logView.append("-> انتظار GitHub لفهرسة الملفات...\n"));
                Thread.sleep(10000); // تأخير لحل مشكلة 404
                
                runOnUiThread(() -> logView.append("-> بدء عملية البناء (Workflow)...\n"));
                triggerWorkflow(repoName);
                
                runOnUiThread(() -> logView.append("-> جاري مراقبة سجل البناء...\n"));
                pollWorkflowLogs(repoName, logView, progress, tvDownload, buildLayout);
                
            } catch (Exception e) {
                runOnUiThread(() -> logView.append("\n❌ فشل: " + e.getMessage() + "\n"));
            }
        }).start();
    }

    void createGitHubRepo(String repoName) throws Exception {
        String json = "{\"name\":\"" + repoName + "\",\"private\":false,\"auto_init\":false,\"default_branch\":\"main\"}";
        githubRequest("POST", "https://api.github.com/user/repos", json);
    }

    void pushFilesToGitHub(File dir, String repoName) throws Exception {
        List<File> allFiles = new ArrayList<>();
        collectAllFiles(dir, allFiles);
        for(File f : allFiles) {
            if(f.getName().equals(".git") || f.getPath().contains("/.git/")) continue;
            String path = dir.toURI().relativize(f.toURI()).getPath();
            String content = Base64.encodeToString(read(f).getBytes("UTF-8"), Base64.NO_WRAP);
            JSONObject obj = new JSONObject(); obj.put("message", "update " + path); obj.put("content", content);
            githubRequest("PUT", "https://api.github.com/repos/" + currentGhUser + "/" + repoName + "/contents/" + path, obj.toString());
        }
    }

    void collectAllFiles(File dir, List<File> out) {
        File[] fs = dir.listFiles(); if(fs == null) return;
        for(File f : fs) { if(f.isDirectory()) collectAllFiles(f, out); else out.add(f); }
    }

    void triggerWorkflow(String repoName) throws Exception {
        // اكتشاف ملف Workflow الحقيقي بدلاً من افتراض build.yml.
        String repoJson = githubRequest("GET", "https://api.github.com/repos/" + currentGhUser + "/" + repoName, null);
        String branch = new JSONObject(repoJson).optString("default_branch", "main");
        String workflowsJson = githubRequest("GET", "https://api.github.com/repos/" + currentGhUser + "/" + repoName + "/actions/workflows", null);
        JSONArray workflows = new JSONObject(workflowsJson).optJSONArray("workflows");
        if(workflows == null || workflows.length() == 0)
            throw new Exception("لم يعثر GitHub على Workflow داخل .github/workflows. تحقق من رفع ملفات YAML إلى الفرع الافتراضي.");
        JSONObject selected = null;
        String[] preferred = {"build-android.yml", "android-build.yml", "build.yml", "codex-build.yml"};
        for(String wanted : preferred) {
            for(int i=0; i<workflows.length(); i++) {
                JSONObject w = workflows.getJSONObject(i);
                if(w.optString("path", "").endsWith("/" + wanted) && "active".equals(w.optString("state"))) { selected=w; break; }
            }
            if(selected != null) break;
        }
        if(selected == null) for(int i=0; i<workflows.length(); i++) {
            JSONObject w=workflows.getJSONObject(i);
            if("active".equals(w.optString("state"))) { selected=w; break; }
        }
        if(selected == null) throw new Exception("ملفات Workflow موجودة لكنها غير مفعّلة في GitHub Actions.");
        String id=String.valueOf(selected.optLong("id",0));
        if("0".equals(id) || id.isEmpty()) throw new Exception("تعذر قراءة رقم Workflow.");
        String json = new JSONObject().put("ref", branch).toString();
        githubRequest("POST", "https://api.github.com/repos/" + currentGhUser + "/" + repoName + "/actions/workflows/" + id + "/dispatches", json);
        Thread.sleep(2500);
    }

    void pollWorkflowLogs(String repoName, TextView logView, ProgressBar progress, TextView tvDownload, LinearLayout layout) throws Exception {
        String runId = null;
        for(int i=0; i<20; i++) {
            String runsJson=githubRequest("GET","https://api.github.com/repos/"+currentGhUser+"/"+repoName+"/actions/runs?per_page=10",null);
            JSONArray arr=new JSONObject(runsJson).optJSONArray("workflow_runs");
            if(arr!=null && arr.length()>0) { runId=arr.getJSONObject(0).getString("id"); break; }
            Thread.sleep(2000);
        }
        if(runId==null) throw new Exception("لم يتم العثور على عملية بناء. تحقق من تفعيل GitHub Actions ووجود workflow_dispatch.");
        while(true) {
            JSONObject runObj=new JSONObject(githubRequest("GET","https://api.github.com/repos/"+currentGhUser+"/"+repoName+"/actions/runs/"+runId,null));
            String status=runObj.optString("status"), conclusion=runObj.optString("conclusion");
            JSONObject jobsObj=new JSONObject(githubRequest("GET","https://api.github.com/repos/"+currentGhUser+"/"+repoName+"/actions/runs/"+runId+"/jobs?per_page=50",null));
            JSONArray jobs=jobsObj.optJSONArray("jobs");
            StringBuilder report=new StringBuilder("GitHub Actions - سجل البناء\n\n");
            if(jobs!=null) for(int j=0;j<jobs.length();j++) {
                JSONObject job=jobs.getJSONObject(j);
                report.append(stageIcon(job.optString("conclusion"),job.optString("status"))).append(" ").append(job.optString("name","Build")).append("\n");
                JSONArray steps=job.optJSONArray("steps");
                if(steps!=null) for(int k=0;k<steps.length();k++) {
                    JSONObject step=steps.getJSONObject(k);
                    report.append("   ").append(stageIcon(step.optString("conclusion"),step.optString("status"))).append(" ").append(step.optString("name","Step")).append("\n");
                }
            }
            report.append("\nالحالة: ").append(status);
            if(!conclusion.isEmpty()) report.append(" / ").append(conclusion);
            final String shown=report.toString();
            runOnUiThread(() -> logView.setText(shown));
            if("completed".equals(status)) {
                if("success".equals(conclusion)) {
                    runOnUiThread(() -> { logView.append("\n\n✅ اكتمل البناء بنجاح!"); tvDownload.setVisibility(View.VISIBLE); progress.setVisibility(View.VISIBLE); progress.setProgress(0); });
                    downloadApk(repoName,runId,logView,progress); break;
                }
                throw new Exception("فشل البناء: "+conclusion+". راجع الخطوات أعلاه.");
            }
            Thread.sleep(5000);
        }
    }

    String stageIcon(String conclusion,String status) {
        if("success".equals(conclusion)) return "🟢";
        if("failure".equals(conclusion) || "cancelled".equals(conclusion)) return "🔴";
        if("in_progress".equals(status) || "queued".equals(status)) return "🟡";
        return "⚪";
    }

    void downloadApk(String repoName, String runId, TextView logView, ProgressBar progress) throws Exception {
        String artJson = githubRequest("GET", "https://api.github.com/repos/" + currentGhUser + "/" + repoName + "/actions/runs/" + runId + "/artifacts", null);
        JSONObject artObj = new JSONObject(artJson);
        JSONArray arts = artObj.getJSONArray("artifacts");
        if(arts.length() == 0) throw new Exception("لا توجد Artifacts");
        
        String downloadUrl = arts.getJSONObject(0).getString("archive_download_url");
        
        URL url = new URL(downloadUrl);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestProperty("Authorization", "Bearer " + currentGhToken);
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        
        File downloads=Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS); downloads.mkdirs();
        File artifactZip=new File(getCacheDir(),repoName+"_artifact.zip");
        InputStream in=conn.getInputStream(); FileOutputStream out=new FileOutputStream(artifactZip);
        byte[] buf=new byte[8192]; int n; long total=conn.getContentLength(); long downloaded=0; int lastPct=-1;
        while((n=in.read(buf))>0){out.write(buf,0,n);downloaded+=n;if(total>0){int pct=(int)(downloaded*100/total);if(pct>lastPct+3){lastPct=pct;final int p=pct;runOnUiThread(()->progress.setProgress(p));}}}
        out.close();in.close();
        File apkFile=null; ZipInputStream zis=new ZipInputStream(new FileInputStream(artifactZip)); ZipEntry entry;
        while((entry=zis.getNextEntry())!=null){if(!entry.isDirectory()&&entry.getName().toLowerCase().endsWith(".apk")){apkFile=new File(downloads,repoName+"_debug.apk");FileOutputStream apkOut=new FileOutputStream(apkFile);while((n=zis.read(buf))>0)apkOut.write(buf,0,n);apkOut.close();break;}zis.closeEntry();}zis.close();artifactZip.delete();
        if(apkFile==null)throw new Exception("لم يتم العثور على ملف APK داخل ناتج البناء");
        final File finalApk=apkFile;
        runOnUiThread(()->{progress.setProgress(100);logView.append("-> اكتمل التحميل 100%: "+finalApk.getAbsolutePath()+"\n");new AlertDialog.Builder(this).setTitle("بناء ناجح").setMessage("تم بناء APK وحفظه في مجلد التنزيلات.").setPositiveButton("حسناً",null).show();});
    }

    String githubRequest(String method, String urlStr, String body) throws Exception {
        URL url = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod(method);
        conn.setRequestProperty("Authorization", "Bearer " + currentGhToken);
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        conn.setRequestProperty("User-Agent", "CodexSAS-Android");
        if(body != null) {
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            OutputStream os = conn.getOutputStream(); os.write(body.getBytes("UTF-8")); os.close();
        }
        int code = conn.getResponseCode();
        if(code >= 400 && code != 422) {
            InputStream err = conn.getErrorStream();
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            if(err != null) { byte[] buf = new byte[4096]; int n; while((n=err.read(buf))!=-1) b.write(buf,0,n); }
            throw new Exception("GitHub API Error ("+code+"): " + b.toString("UTF-8"));
        }
        InputStream in = conn.getInputStream();
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[4096]; int n; while((n=in.read(buf))!=-1) b.write(buf,0,n);
        in.close();
        return b.toString("UTF-8");
    }

    // ============ تصدير ZIP ============
    void exportZip(File dir) {
        try {
            File zipFile = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), dir.getName() + ".zip");
            ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zipFile));
            zipDir(dir, dir, zos);
            zos.close();
            toast("تم الحفظ في التنزيلات:\n" + zipFile.getName());
        } catch(Exception e) { toast("فشل التصدير: " + e.getMessage()); }
    }

    void zipDir(File rootDir, File f, ZipOutputStream z) throws Exception {
        File[] fs = f.listFiles(); if(fs == null) return;
        byte[] b = new byte[8192];
        for(File x : fs) {
            if(x.isDirectory()) zipDir(rootDir, x, z);
            else {
                String name = rootDir.toURI().relativize(x.toURI()).getPath();
                z.putNextEntry(new ZipEntry(name));
                FileInputStream in = new FileInputStream(x);
                int n; while((n = in.read(b)) > 0) z.write(b, 0, n);
                in.close(); z.closeEntry();
            }
        }
    }

    void pickZip() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT); i.setType("application/zip");
        startActivityForResult(i, 10);
    }

    @Override protected void onActivityResult(int r,int c,Intent data) {
        super.onActivityResult(r,c,data);
        if(r==11 && c==RESULT_OK && data!=null && data.getData()!=null){ installProjectIcon(data.getData()); return; }
        if(r==10 && c==RESULT_OK && data!=null) {
            try {
                File dest = new File(workspace, "Imported_"+System.currentTimeMillis()); dest.mkdirs();
                unzip(getContentResolver().openInputStream(data.getData()), dest);
                currentProject = dest; currentFile = findFirst(dest); activeTab="editor"; render();
            } catch(Exception e) { toast("فشل الاستيراد"); }
        }
    }

    void unzip(InputStream in,File dest)throws Exception{
        ZipInputStream z=new ZipInputStream(in); ZipEntry e; byte[] b=new byte[8192];
        while((e=z.getNextEntry())!=null){
            File out=new File(dest,e.getName());
            if(!out.getCanonicalPath().startsWith(dest.getCanonicalPath()+File.separator))continue;
            if(e.isDirectory())out.mkdirs();
            else{ out.getParentFile().mkdirs(); FileOutputStream o=new FileOutputStream(out); int n; while((n=z.read(b))>0)o.write(b,0,n); o.close(); }
            z.closeEntry();
        } z.close();
    }
}