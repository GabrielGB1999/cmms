package com.grash.configuration;

import com.grash.job.DeleteDemoCompaniesJob;
import lombok.extern.slf4j.Slf4j;
import org.quartz.*;
import org.quartz.listeners.JobListenerSupport;
import org.springframework.boot.autoconfigure.quartz.SchedulerFactoryBeanCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class QuartzConfig {

    @Bean
    public JobDetail deleteDemoCompaniesJobDetail() {
        return JobBuilder.newJob(DeleteDemoCompaniesJob.class)
                .withIdentity("deleteDemoCompaniesJob")
                .storeDurably()
                .build();
    }
    @Bean
    public Trigger deleteDemoCompaniesTrigger() {
        return TriggerBuilder.newTrigger()
                .forJob(deleteDemoCompaniesJobDetail())
                .withIdentity("deleteDemoCompaniesTrigger")
                .withSchedule(SimpleScheduleBuilder.simpleSchedule()
                        .withIntervalInHours(1)
                        .repeatForever())
                .build();
    }

    @Bean
    public SchedulerFactoryBeanCustomizer jobFailureLoggingCustomizer() {
        return schedulerFactoryBean -> schedulerFactoryBean.setGlobalJobListeners(new JobFailureLoggingListener());
    }

    // A failing job only fails that one firing; Quartz keeps its trigger. This makes the failure visible.
    @Slf4j
    static class JobFailureLoggingListener extends JobListenerSupport {

        @Override
        public String getName() {
            return "jobFailureLoggingListener";
        }

        @Override
        public void jobWasExecuted(JobExecutionContext context, JobExecutionException jobException) {
            if (jobException == null) {
                return;
            }
            JobDetail jobDetail = context == null ? null : context.getJobDetail();
            log.error("Quartz job {} of group {} failed",
                    jobDetail == null ? "unknown" : jobDetail.getKey().getName(),
                    jobDetail == null ? "unknown" : jobDetail.getKey().getGroup(),
                    jobException);
        }
    }
}
