package com.inno.paymentservice.config;

import jakarta.annotation.PostConstruct;
import liquibase.Contexts;
import liquibase.LabelExpression;
import liquibase.Liquibase;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class MongoLiquibaseRunner {

    @Value("${spring.mongodb.uri}")
    private String mongoUri;

    @PostConstruct
    public void runMigrations() throws Exception {
        ClassLoaderResourceAccessor accessor = new ClassLoaderResourceAccessor();

        Database database = DatabaseFactory.getInstance()
                .openDatabase(mongoUri, null, null, null, null, null, null, accessor);

        try (Liquibase liquibase = new Liquibase(
                "db/changelog/db.changelog-master.xml", accessor, database)) {

            liquibase.update(new Contexts(), new LabelExpression());
        }
    }
}
