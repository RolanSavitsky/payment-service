package com.inno.paymentservice.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class RandomNumberClient {

    private final RestClient restClient;
    private final String url;

    public RandomNumberClient(@Value("${random-api.url}") String url){
        this.restClient = RestClient.create();
        this.url = url;
    }

    public int getRandomNumber(){
        String body = restClient.get()
                .uri(url)
                .retrieve()
                .body(String.class);

        return Integer.parseInt(body.strip());
    }
}
