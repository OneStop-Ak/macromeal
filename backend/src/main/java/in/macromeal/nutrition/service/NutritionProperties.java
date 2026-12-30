package in.macromeal.nutrition.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("macromeal.nutrition")
public record NutritionProperties(boolean blockPublicationOnUnverifiedSources, String toleranceDisclosure) {}
