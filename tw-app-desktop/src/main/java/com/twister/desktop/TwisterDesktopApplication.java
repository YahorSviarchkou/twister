package com.twister.desktop;

import com.twister.workflow.WorkflowConfiguration;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** The assembly: the screens below this package, and the modules through their auto-configurations. */
// TODO(discuss): the exclusion stays until the ports have adapters (M2 persistence) and CurrentActor has an
// implementation. The workflow beans need them, so with the auto-configuration the context fails on the first missing
// one.
@SpringBootApplication(exclude = WorkflowConfiguration.class)
public class TwisterDesktopApplication {}
