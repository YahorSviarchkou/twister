package com.twister.workflow;

import com.twister.workflow.order.ApprovalProperties;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationExcludeFilter;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.ComponentScan.Filter;
import org.springframework.context.annotation.FilterType;

/**
 * The order use cases. Access has its own auto-configuration without a scan ({@code AccessConfiguration}), so an app
 * can sign people in before the order ports have adapters.
 */
@AutoConfiguration
@ComponentScan(
        basePackages = "com.twister.workflow",
        excludeFilters = {
            @Filter(type = FilterType.CUSTOM, classes = AutoConfigurationExcludeFilter.class),
            @Filter(type = FilterType.REGEX, pattern = "com\\.twister\\.workflow\\.access\\..*")
        })
@EnableConfigurationProperties(ApprovalProperties.class)
public class WorkflowConfiguration {}
