package com.salespipeline.app;

import static org.junit.Assert.assertEquals;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/** Runs the examples in testdata/validation-cases.json, which the server's tests use too. */
public class ValidationRulesTest {

    @Test
    public void emails() throws Exception {
        JSONArray emails = cases().getJSONArray("emails");
        for (int i = 0; i < emails.length(); i++) {
            JSONObject example = emails.getJSONObject(i);
            String expected = example.isNull("result") ? null : example.getString("result");
            assertEquals(example.toString(), expected, EmailRules.normalise(example.getString("input")));
        }
    }

    @Test
    public void passwords() throws Exception {
        JSONArray passwords = cases().getJSONArray("passwords");
        for (int i = 0; i < passwords.length(); i++) {
            JSONObject example = passwords.getJSONObject(i);
            Set<PasswordRules.Rule> expected = EnumSet.noneOf(PasswordRules.Rule.class);
            JSONArray broken = example.getJSONArray("broken");
            for (int j = 0; j < broken.length(); j++) {
                expected.add(PasswordRules.Rule.valueOf(broken.getString(j).toUpperCase(Locale.ROOT)));
            }
            assertEquals(example.toString(), expected,
                    PasswordRules.broken(example.getString("password"), example.getString("email")));
        }
    }

    private static JSONObject cases() throws Exception {
        try (InputStream file = ValidationRulesTest.class.getResourceAsStream("/validation-cases.json")) {
            return new JSONObject(new String(file.readAllBytes(), StandardCharsets.UTF_8));
        }
    }
}
