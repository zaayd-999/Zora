package com.zora.zora;
import com.zora.zora.connector.DatabaseConnector;
import com.zora.zora.connector.PostgresDatabaseManager;
import com.zora.zora.connector.QueryResult;
import com.zora.zora.connector.QueryResults;

import java.util.List;
import java.util.Map;

public class Main {
    public static void main(String[] args) {
        DatabaseConnector<QueryResult,QueryResults> postgresConnector = new PostgresDatabaseManager();
        postgresConnector.connect();
    }
}
