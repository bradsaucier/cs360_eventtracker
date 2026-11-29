package com.example.bradsaucier_eventtracker;

import android.content.Intent;
import android.database.sqlite.SQLiteException;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.example.bradsaucier_eventtracker.databinding.ActivityLoginBinding;

public class MainActivity extends AppCompatActivity {

    private ActivityLoginBinding binding;
    private DatabaseHelper databaseHelper;
    private SessionManager sessionManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        databaseHelper = DatabaseHelper.getInstance(this);
        sessionManager = new SessionManager(this);

        if (sessionManager.hasActiveSession()) {
            openEvents();
            return;
        }

        binding.loginSigninButton.setOnClickListener(v -> handleLogin());
        binding.loginCreateButton.setOnClickListener(v -> handleCreateAccount());
    }

    private void handleLogin() {
        Credentials credentials = readCredentials();
        if (credentials == null) {
            return;
        }

        setLoginControlsEnabled(false);
        AppExecutors.runDatabaseTask(() -> {
            User user;
            try {
                user = databaseHelper.authenticate(credentials.username, credentials.password);
            } catch (SQLiteException failure) {
                showDatabaseError(failure);
                return;
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                setLoginControlsEnabled(true);
                if (user == null) {
                    binding.loginValidationText.setText(R.string.login_validation_invalid);
                    return;
                }
                sessionManager.startSession(user);
                openEvents();
            });
        });
    }

    private void handleCreateAccount() {
        Credentials credentials = readCredentials();
        if (credentials == null) {
            return;
        }

        if (credentials.password.length() < 6) {
            binding.loginPasswordLayout.setError(getString(R.string.password_too_short));
            return;
        }

        setLoginControlsEnabled(false);
        AppExecutors.runDatabaseTask(() -> {
            DatabaseHelper.CreateUserResult result;
            User user;
            try {
                result = databaseHelper.createUser(credentials.username, credentials.password);
                user = result == DatabaseHelper.CreateUserResult.CREATED
                        ? databaseHelper.authenticate(credentials.username, credentials.password)
                        : null;
            } catch (SQLiteException failure) {
                showDatabaseError(failure);
                return;
            }

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                setLoginControlsEnabled(true);
                if (result == DatabaseHelper.CreateUserResult.USERNAME_TAKEN) {
                    binding.loginUsernameLayout.setError(getString(R.string.username_taken));
                    return;
                }
                if (result != DatabaseHelper.CreateUserResult.CREATED || user == null) {
                    binding.loginValidationText.setText(R.string.account_create_failed);
                    return;
                }
                sessionManager.startSession(user);
                openEvents();
            });
        });
    }

    private void showDatabaseError(SQLiteException failure) {
        int message = DatabaseHelper.errorMessage(failure);
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            setLoginControlsEnabled(true);
            binding.loginValidationText.setText(message);
        });
    }

    private Credentials readCredentials() {
        String username = textValue(binding.loginUsernameEdit.getText());
        String password = textValue(binding.loginPasswordEdit.getText());
        binding.loginUsernameLayout.setError(null);
        binding.loginPasswordLayout.setError(null);

        if (username.isEmpty() || password.isEmpty()) {
            binding.loginValidationText.setText(R.string.login_validation_missing);
            return null;
        }

        binding.loginValidationText.setText(R.string.login_validation_ready);
        return new Credentials(username, password);
    }

    private void setLoginControlsEnabled(boolean enabled) {
        binding.loginSigninButton.setEnabled(enabled);
        binding.loginCreateButton.setEnabled(enabled);
    }

    private void openEvents() {
        startActivity(new Intent(this, EventsActivity.class));
        finish();
    }

    private String textValue(CharSequence value) {
        return value == null ? "" : value.toString().trim();
    }

    private static final class Credentials {
        private final String username;
        private final String password;

        private Credentials(String username, String password) {
            this.username = username;
            this.password = password;
        }
    }
}
