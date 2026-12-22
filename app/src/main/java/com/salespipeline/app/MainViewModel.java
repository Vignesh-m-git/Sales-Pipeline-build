package com.salespipeline.app;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.security.GeneralSecurityException;
import java.util.concurrent.Executor;

/** Holds the session of whoever is signed in, renews it when it gets old and ends it on request. */
public final class MainViewModel extends AndroidViewModel {

    enum Status { SIGNED_IN, SIGNED_OUT, SESSION_ENDED }

    private final AuthApi api = new AuthApi();
    private final SessionStore sessions;
    private final Executor main;
    private final MutableLiveData<Status> status;
    @Nullable private Session session;

    public MainViewModel(@NonNull Application application) {
        super(application);
        sessions = new SessionStore(application);
        main = ContextCompat.getMainExecutor(application);
        session = sessions.load();
        status = new MutableLiveData<>(session == null ? Status.SIGNED_OUT : Status.SIGNED_IN);
        if (session != null && session.needsRenewal()) renew(session);
    }

    LiveData<Status> status() {
        return status;
    }

    /** Returns null when nobody is signed in. */
    @Nullable
    String email() {
        return session == null ? null : session.email;
    }

    void signOut() {
        Session ending = session;
        if (ending == null) return;
        forgetSession(Status.SIGNED_OUT);
        AuthApi.BACKGROUND.execute(() -> {
            try {
                // An expired token can't end its session on the server, so get a working one first.
                Session current = ending.needsRenewal() ? api.refresh(ending.refreshToken) : ending;
                api.signOut(current.accessToken);
            } catch (AuthException e) {
                // Offline, or already over. Either way, this phone has forgotten the session.
            }
        });
    }

    private void renew(Session old) {
        AuthApi.BACKGROUND.execute(() -> {
            try {
                Session renewed = api.refresh(old.refreshToken);
                main.execute(() -> replaceSession(renewed));
            } catch (AuthException e) {
                // Without a connection, stay signed in and try again next time.
                if (e.problems.contains(Problem.SESSION_ENDED)) {
                    main.execute(() -> forgetSession(Status.SESSION_ENDED));
                }
            }
        });
    }

    private void replaceSession(Session renewed) {
        if (session == null) return; // Signed out in the meantime.
        session = renewed;
        try {
            sessions.save(renewed);
        } catch (GeneralSecurityException e) {
            sessions.clear(); // The old session no longer works, so don't leave it behind.
        }
    }

    private void forgetSession(Status reason) {
        session = null;
        sessions.clear();
        status.setValue(reason);
    }
}
