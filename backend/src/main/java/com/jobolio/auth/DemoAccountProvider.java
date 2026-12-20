package com.jobolio.auth;

import com.jobolio.user.User;

public interface DemoAccountProvider {
    User ensureDemoUserSeeded();
}
