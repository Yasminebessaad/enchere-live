package com.bidding.settlement_notification_service.config;
import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class MessagingConfig {

    public static final String EXCHANGE_NAME = "bidding.notifications.exchange";
    public static final String OUTBID_QUEUE = "outbid.alert.queue";
    public static final String WINNER_QUEUE = "winner.receipt.queue";

    @Bean
    public TopicExchange notificationExchange() {
        return new TopicExchange(EXCHANGE_NAME);
    }

    @Bean
    public Queue outbidQueue() {
        return new Queue(OUTBID_QUEUE, true);
    }

    @Bean
    public Queue winnerQueue() {
        return new Queue(WINNER_QUEUE, true);
    }

    @Bean
    public Binding bindOutbid(Queue outbidQueue, TopicExchange notificationExchange) {
        return BindingBuilder.bind(outbidQueue).to(notificationExchange).with("notification.outbid");
    }

    @Bean
    public Binding bindWinner(Queue winnerQueue, TopicExchange notificationExchange) {
        return BindingBuilder.bind(winnerQueue).to(notificationExchange).with("notification.winner");
    }

    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    @Bean
    @LoadBalanced
    public RestClient.Builder loadBalancedRestClientBuilder() {
        return RestClient.builder();
    }
}
