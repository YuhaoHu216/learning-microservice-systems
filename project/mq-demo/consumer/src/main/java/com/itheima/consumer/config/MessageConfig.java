package com.itheima.consumer.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.springframework.amqp.core.Queue;
@Configuration
public class MessageConfig {
    @Bean
    public Queue objectQueue(){
        return new Queue("object.queue");
    }
}
