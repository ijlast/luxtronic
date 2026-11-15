workspace "Luxtronik System Context" {

    model {

        homeowner = person "Homeowner"
            "Monitors and configures the heating system"

        homeAssistant = softwareSystem "Home Assistant"
            "Primary home automation platform"

        luxtronikBridge = softwareSystem "Luxtronik Bridge"
            "Spring Boot bridge exposing REST APIs for monitoring and controlling Luxtronik-controlled heat pumps"

        luxtronikController = softwareSystem "Luxtronik Controller"
            "Embedded controller integrated into an Alpha Innotec heat pump"

        homeowner -> homeAssistant
            "Monitors and controls heating"

        homeowner -> luxtronikBridge
            "Direct administration and advanced configuration via REST API"

        luxtronikBridge -> homeAssistant
            "Publishes heat pump telemetry and status information"

        luxtronikBridge -> luxtronikController
            "Communicates using the proprietary Luxtronik protocol"
    }

    views {

        systemContext luxtronikBridge {
            include *
            autoLayout
        }

        theme default
    }
}