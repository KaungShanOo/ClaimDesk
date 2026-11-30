package com.kaungshanoo.claimdesk.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Background jobs: the email outbox poller and, in the public demo, the nightly data reset. */
@Configuration
@EnableScheduling
public class SchedulingConfig {}
