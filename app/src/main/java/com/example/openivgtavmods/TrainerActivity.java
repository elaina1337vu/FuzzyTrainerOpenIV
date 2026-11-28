package com.example.openivgtavmods;

import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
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

/** Phase 1 trainer configuration screen. These switches save a local profile only;
 * they do not modify the running game until a verified runtime adapter is implemented. */
public class TrainerActivity extends AppCompatActivity {
    private SharedPreferences prefs;
    private LinearLayout root;
    private TextView connectionStatus;
    private int dp(float n) { return (int)(n * getResources().getDisplayMetrics().density + .5f); }

    @Override public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("trainer_profile", MODE_PRIVATE);
        buildScreen();
    }

    private TextView text(String value, int size, int color) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color); return t;
    }
    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); c.setPadding(dp(16),dp(14),dp(16),dp(14));
        GradientDrawable bg = new GradientDrawable(); bg.setColor(0x443E5A86); bg.setCornerRadius(dp(20)); bg.setStroke(dp(1),0x88D2D8F5); c.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2); lp.bottomMargin=dp(14); root.addView(c,lp); return c;
    }
    private void gap(LinearLayout box, int h) { View v=new View(this); box.addView(v,new LinearLayout.LayoutParams(1,dp(h))); }
    private void buildScreen() {
        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true);
        root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(dp(18),dp(24),dp(18),dp(24)); root.setBackgroundColor(0xFF202F66); scroll.addView(root); setContentView(scroll);
        TextView title=text("GTA V TRAINER",25,0xFFF5F6FF); title.setTypeface(Typeface.DEFAULT,Typeface.BOLD); root.addView(title);
        root.addView(text("Fuzzy Android Port · Trainer Phase 1",14,0xFFD4D9EF)); gap(root,16);
        LinearLayout status=card(); status.addView(text("RUNTIME STATUS",12,0xFFBFC8E8)); gap(status,8);
        connectionStatus=text("Not connected to game runtime",15,0xFFFFD18A); status.addView(connectionStatus); gap(status,6);
        status.addView(text("The profile below is saved on this device. It is a configuration preview and does not activate cheats in-game yet.",12,0xFFCDD3E9));

        addGroup("PLAYER", new Feature[]{
            new Feature("player_invincible","Invincibility", "Player protection profile"),
            new Feature("player_stamina","Unlimited stamina", "Stamina option"),
            new Feature("player_wanted_lock","Lock wanted level", "Wanted-level option")
        });
        addGroup("VEHICLE", new Feature[]{
            new Feature("vehicle_repair","Quick vehicle repair", "Vehicle maintenance option"),
            new Feature("vehicle_handling","Handling assist", "Vehicle handling profile")
        });
        addGroup("WORLD", new Feature[]{
            new Feature("world_freeze_time","Freeze time", "World time option"),
            new Feature("world_clear_weather","Clear weather", "Weather preference")
        });

        LinearLayout actions=card();
        Button reset=new Button(this); reset.setText("Reset trainer profile"); reset.setAllCaps(false); reset.setOnClickListener(v->{ prefs.edit().clear().apply(); recreate(); Toast.makeText(this,"Trainer profile reset",Toast.LENGTH_SHORT).show(); }); actions.addView(reset,new LinearLayout.LayoutParams(-1,-2)); gap(actions,8);
        Button back=new Button(this); back.setText("Back to Mod Manager"); back.setAllCaps(false); back.setOnClickListener(v->finish()); actions.addView(back,new LinearLayout.LayoutParams(-1,-2));
        root.addView(text("Next phase: verify a game-specific runtime bridge and supported game-build offsets before any feature can be applied.",12,0xFFCDD3E9));
    }
    private void addGroup(String heading, Feature[] features) {
        LinearLayout c=card(); c.addView(text(heading,12,0xFFBFC8E8)); gap(c,6);
        for (Feature f:features) {
            Switch sw=new Switch(this); sw.setText(f.title); sw.setTextColor(0xFFFFFFFF); sw.setTextSize(15); sw.setChecked(prefs.getBoolean(f.key,false));
            sw.setOnCheckedChangeListener((button,checked)->prefs.edit().putBoolean(f.key,checked).apply()); c.addView(sw);
            TextView desc=text(f.description,11,0xFFCDD3E9); c.addView(desc); gap(c,5);
        }
    }
    private static final class Feature { final String key,title,description; Feature(String k,String t,String d){key=k;title=t;description=d;} }
}
