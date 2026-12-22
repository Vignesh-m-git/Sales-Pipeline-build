package com.salespipeline.app;

import android.os.Bundle;

import androidx.activity.EdgeToEdge;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.salespipeline.app.databinding.ActivityMainBinding;

/** The first screen after signing in. Anyone who isn't signed in is sent to AuthActivity. */
public final class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        MainViewModel model = new ViewModelProvider(this).get(MainViewModel.class);
        if (model.email() == null) {
            openSignIn(false);
            return;
        }

        ActivityMainBinding views = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(views.getRoot());
        ScreenEdges.keepContentClear(views.getRoot());
        views.accountEmail.setText(model.email());
        views.signOut.setOnClickListener(view -> model.signOut());
        model.status().observe(this, status -> {
            if (status != MainViewModel.Status.SIGNED_IN) {
                openSignIn(status == MainViewModel.Status.SESSION_ENDED);
            }
        });
    }

    private void openSignIn(boolean sessionEnded) {
        startActivity(AuthActivity.intent(this, sessionEnded));
        finish();
    }
}
