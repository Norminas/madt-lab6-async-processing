package com.example.asyncprocessing;

import android.os.Handler;
import android.os.Looper;
import android.util.Patterns;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.asyncprocessing.weather.Forecast;
import com.example.asyncprocessing.weather.MeteoClient;
import com.example.asyncprocessing.weather.Place;
import com.google.android.gms.tasks.Task;
import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.FirebaseTooManyRequestsException;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;
import com.google.firebase.auth.FirebaseAuthWeakPasswordException;
import com.google.firebase.auth.FirebaseUser;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Screen state survives rotations. Only the main thread changes it. */
public final class WeatherModel extends ViewModel {
    private final MutableLiveData<Boolean> changed = new MutableLiveData<>(true);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final FirebaseAuth.AuthStateListener listener = this::sessionChanged;

    private FirebaseAuth auth;
    private String uid;
    private MeteoClient request;
    private boolean cleared;
    private List<Place> places = Collections.emptyList();

    boolean registering;
    boolean signingIn;
    int authError;
    String query = "";
    List<Place> matches = Collections.emptyList();
    Place selected;
    List<Forecast> forecast = Collections.emptyList();
    boolean loading;
    boolean failed;

    LiveData<Boolean> changes() {
        return changed;
    }

    void connect(FirebaseAuth firebase) {
        if (auth != null) return;
        auth = firebase;
        auth.addAuthStateListener(listener);
        sessionChanged(auth);
    }

    boolean signedIn() {
        return uid != null;
    }

    private static String uidOf(FirebaseUser user) {
        return user == null ? null : user.getUid();
    }

    private void sessionChanged(FirebaseAuth firebase) {
        String newUid = uidOf(firebase.getCurrentUser());
        if (cleared || java.util.Objects.equals(uid, newUid)) return;
        cancel();
        uid = newUid;
        signingIn = registering = failed = false;
        authError = 0;
        query = "";
        selected = null;
        forecast = Collections.emptyList();
        places = matches = Collections.emptyList();
        if (signedIn()) load(null);
        else changed.setValue(true);
    }

    void switchMode() {
        if (signingIn) return;
        registering = !registering;
        authError = 0;
        changed.setValue(true);
    }

    void authenticate(String email, String password) {
        if (auth == null || signingIn || signedIn()) return;
        authError = 0;
        if (email.isEmpty() || password.isEmpty()) authError = R.string.required;
        else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) authError = R.string.invalid_email;
        else if (registering && password.length() < 6) authError = R.string.weak_password;
        signingIn = authError == 0;
        changed.setValue(true);
        if (!signingIn) return;
        (registering ? auth.createUserWithEmailAndPassword(email, password)
                : auth.signInWithEmailAndPassword(email, password))
                .addOnCompleteListener(task -> {
                    if (cleared || !signingIn) return;
                    if (task.isSuccessful()) {
                        sessionChanged(auth);
                    } else {
                        signingIn = false;
                        authError = errorMessage(task.getException());
                        changed.setValue(true);
                    }
                });
    }

    private int errorMessage(Exception e) {
        if (e instanceof FirebaseNetworkException) return R.string.network_failed;
        if (e instanceof FirebaseTooManyRequestsException) return R.string.too_many;
        if (e instanceof FirebaseAuthWeakPasswordException) return R.string.weak_password;
        if (e instanceof FirebaseAuthException
                && "ERROR_OPERATION_NOT_ALLOWED".equals(((FirebaseAuthException) e).getErrorCode())) {
            return R.string.auth_disabled;
        }
        return registering ? R.string.signup_failed : R.string.login_failed;
    }

    void signOut() {
        auth.signOut();
        sessionChanged(auth);
    }

    void search(String text) {
        if (query.equals(text)) return;
        query = text;
        if (selected != null) clearSelection();
        matches = Place.filter(places, query);
        changed.setValue(true);
    }

    void closeForecast() {
        if (selected == null) return;
        clearSelection();
        changed.setValue(true);
    }

    private void clearSelection() {
        cancel();
        selected = null;
        forecast = Collections.emptyList();
        failed = false;
    }

    void load(Place target) {
        if (!signedIn() || cleared) return;
        FirebaseUser user = auth.getCurrentUser();
        if (user == null || !uid.equals(user.getUid())) {
            sessionChanged(auth);
            return;
        }
        cancel();
        selected = target;
        forecast = Collections.emptyList();
        loading = true;
        failed = false;
        // A saved Firebase user may have been disabled or deleted since sign-in.
        Task<Void> verification = user.reload();
        MeteoClient client = new MeteoClient(uid, () -> uidOf(auth.getCurrentUser()),
                verification::isSuccessful);
        request = client;
        changed.setValue(true);
        verification.addOnCompleteListener(task -> {
            if (!isCurrentRequest(client)) return;
            if (task.isSuccessful()) {
                fetch(client, target);
            } else if (task.getException() instanceof FirebaseAuthInvalidUserException) {
                signOut();
            } else {
                finish(client, null, Collections.emptyList());
            }
        });
    }

    private void fetch(MeteoClient client, Place target) {
        worker.execute(() -> {
            try {
                if (target == null) {
                    List<Place> directory = client.places();
                    main.post(() -> finish(client, directory, Collections.emptyList()));
                } else {
                    List<Forecast> rows = ForecastTimes.upcoming(client.forecast(target.code), System.currentTimeMillis());
                    main.post(() -> finish(client, null, rows));
                }
            } catch (IOException e) {
                main.post(() -> finish(client, null, Collections.emptyList()));
            }
        });
    }

    private boolean isCurrentRequest(MeteoClient client) {
        if (client != request) return false;
        // The account may have changed before Firebase delivered its listener callback.
        sessionChanged(auth);
        return client == request;
    }

    private void finish(MeteoClient client, List<Place> directory, List<Forecast> rows) {
        if (!isCurrentRequest(client)) return;
        request = null;
        loading = false;
        failed = directory == null && rows.isEmpty();
        if (directory != null) {
            places = directory;
            matches = Place.filter(places, query);
        }
        forecast = rows;
        changed.setValue(true);
    }

    private void cancel() {
        if (request != null) request.cancel();
        request = null;
        loading = false;
    }

    @Override protected void onCleared() {
        cleared = true;
        cancel();
        if (auth != null) auth.removeAuthStateListener(listener);
        worker.shutdownNow();
    }
}
