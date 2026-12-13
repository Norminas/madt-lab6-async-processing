package com.example.asyncprocessing;

import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.lifecycle.ViewModelProvider;

import com.example.asyncprocessing.databinding.LoginBinding;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;

public final class MainActivity extends AppCompatActivity {
    private FrameLayout content;
    private LoginBinding login;
    private WeatherScreen weather;
    private WeatherModel model;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        content = new FrameLayout(this);
        setContentView(content);
        ViewCompat.setOnApplyWindowInsetsListener(content, (view, insets) -> {
            Insets padding = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            view.setPadding(padding.left, padding.top, padding.right, padding.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        if (FirebaseApp.getApps(this).isEmpty()) {
            showMissingConfig();
            return;
        }
        model = new ViewModelProvider(this).get(WeatherModel.class);
        model.connect(FirebaseAuth.getInstance());
        model.changes().observe(this, ignored -> render());
    }

    private void showMissingConfig() {
        login = LoginBinding.inflate(getLayoutInflater(), content, true);
        login.intro.setText(R.string.no_config);
        login.email.setEnabled(false);
        login.password.setEnabled(false);
        login.submit.setEnabled(false);
        login.changeMode.setVisibility(View.GONE);
    }

    private void render() {
        if (model.signedIn()) {
            if (weather == null) {
                content.removeAllViews();
                login = null;
                weather = new WeatherScreen(this, content, model);
            }
            weather.render();
            return;
        }
        if (weather != null) {
            weather.dispose();
            weather = null;
            content.removeAllViews();
        }
        if (login == null) {
            login = LoginBinding.inflate(getLayoutInflater(), content, true);
            login.changeMode.setOnClickListener(v -> model.switchMode());
            login.submit.setOnClickListener(v -> {
                hideKeyboard();
                model.authenticate(String.valueOf(login.email.getText()).trim(),
                        String.valueOf(login.password.getText()));
            });
            login.password.setOnEditorActionListener((v, action, event) -> {
                if (action != EditorInfo.IME_ACTION_DONE) return false;
                login.submit.performClick();
                return true;
            });
        }
        login.intro.setText(model.registering ? R.string.register_intro : R.string.intro);
        login.submit.setText(model.registering ? R.string.register : R.string.sign_in);
        login.changeMode.setText(model.registering ? R.string.sign_in : R.string.register);
        login.submit.setEnabled(!model.signingIn);
        login.changeMode.setEnabled(!model.signingIn);
        login.email.setEnabled(!model.signingIn);
        login.password.setEnabled(!model.signingIn);
        login.authProgress.setVisibility(model.signingIn ? View.VISIBLE : View.GONE);
        login.loginError.setVisibility(model.authError == 0 ? View.GONE : View.VISIBLE);
        if (model.authError != 0) login.loginError.setText(model.authError);
    }

    void hideKeyboard() {
        new WindowInsetsControllerCompat(getWindow(), content).hide(WindowInsetsCompat.Type.ime());
    }

    @Override public void onLowMemory() {
        super.onLowMemory();
        if (weather != null) weather.lowMemory();
    }
}
