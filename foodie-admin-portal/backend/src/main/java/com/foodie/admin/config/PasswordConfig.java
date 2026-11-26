
package com.foodie.admin.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class PasswordConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
// make reference of this zip file . make admin link ,seller link , raider link on top .if seller want to register they need to click and enter details and similar for rider also . after that it need to go to application section to 
// admin page ,only the admin can verify and accept or reject the rider or seller and remaining in 