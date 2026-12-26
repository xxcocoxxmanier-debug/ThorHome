package probe;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;

/** Affiche l'intent reçu et essaie de lire le jeu, comme le ferait l'émulateur. */
public class ProbeActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Intent intent = getIntent();
        Uri data = intent.getData();
        StringBuilder text = new StringBuilder();
        text.append("paquet ").append(getPackageName()).append('\n');
        text.append("action ").append(intent.getAction()).append('\n');
        text.append("data ").append(data).append('\n');
        if (data != null) {
            try (InputStream in = getContentResolver().openInputStream(data)) {
                text.append("LECTURE OK : ").append(new BufferedReader(new InputStreamReader(in)).readLine()).append('\n');
                try (Cursor c = getContentResolver().query(data, null, null, null, null)) {
                    if (c != null && c.moveToFirst()) text.append("nom ").append(c.getString(0)).append('\n');
                }
            } catch (Exception e) {
                text.append("LECTURE IMPOSSIBLE : ").append(e).append('\n');
            }
        }
        Log.i("PROBE", text.toString());
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(20);
        setContentView(view);
    }
}
