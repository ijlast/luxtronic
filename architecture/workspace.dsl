workspace "Luxtronik Architecture" {

    !identifiers hierarchical

    model {

        homeowner = person "Homeowner" "Monitors and configures the heating system"

        homeAssistant = softwareSystem "Home Assistant" "Primary home automation platform" 

        luxtronikController = softwareSystem "Luxtronik Controller" "Embedded controller integrated into an Alpha Innotec heat pump"

        mqtt = softwareSystem  "Mosquitto Broker" "MQTT broker used for telemetry and Home Assistant discovery"

        luxtronikBridge = softwareSystem "Luxtronik Bridge" "Spring Boot bridge exposing REST APIs for monitoring and controlling Luxtronik-controlled heat pumps" {

            application = container "Luxtronik Bridge Application" "HeatPumpController and REST endpoints" "Spring Boot REST" {

                heatPumpController = component "HeatPumpController" "REST endpoints for reading calculations, parameters and updating settings" "Spring MVC Controller"
                
                heatPumpSocketWrapper = component "HeatPumpSocketWrapper" "TCP socket communication with the Luxtronik Controller" "Java TCP Client"
                
                haosPollingService = component "HAOS Adapter" "Polling service and MQTT publishing" "Spring Boot Scheduled Services"

                haosMqtt = component "HAOS MQTT" "Publishes heat pump telemetry and status information to the MQTT broker" "Spring Boot Service"

                formatConverter = component "FormatConverter" "Converts protocol values to and from human-readable representations" "Converter Pattern"

                calculations = component "Calculations" "Calculation definitions and metadata" "Java Enum"

                parameters = component "Parameters" "Parameter definitions and metadata" "Java Enum"
            }
        }

        homeowner -> homeAssistant "Monitors and controls heating"

        homeowner -> luxtronikBridge "Direct administration and advanced configuration via REST API"

        luxtronikBridge -> homeAssistant "Publishes heat pump telemetry and status information"

        luxtronikBridge -> luxtronikController "Communicates using the proprietary Luxtronik protocol"

        homeowner -> luxtronikBridge.application.heatPumpController "Administration, diagnostics and configuration"

        luxtronikBridge.application.haosPollingService -> luxtronikBridge.application.heatPumpController "Invokes controller methods to obtain heat pump status"

        luxtronikBridge.application.haosPollingService -> luxtronikBridge.application.haosMqtt "Publishes heat pump telemetry and status information"

        luxtronikBridge.application.heatPumpController -> luxtronikBridge.application.heatPumpSocketWrapper "Reads and updates heat pump parameters or reads calculations"

        luxtronikBridge.application.heatPumpController -> luxtronikBridge.application.formatConverter "Uses"

        luxtronikBridge.application.heatPumpController -> luxtronikBridge.application.calculations "Uses"

        luxtronikBridge.application.heatPumpController -> luxtronikBridge.application.parameters "Uses"

        luxtronikBridge.application.heatPumpSocketWrapper -> luxtronikController "Communicates using the proprietary Luxtronik protocol"

        deploymentEnvironment "Home Network" {
            
            deploymentNode "User Devices" {
                 browser = infrastructureNode "Web Browser"
            }

            deploymentNode "Raspberry Pi 4" "Dedicated Home Assistant appliance" {

                deploymentNode "Home Assistant OS" {

                    homeAssistantInstance = softwareSystemInstance homeAssistant

                    deploymentNode "Add-ons" {

                        mqttInstance = softwareSystemInstance mqtt

                         applicationInstance = containerInstance luxtronikBridge.application
                    }
                }
            }

            deploymentNode "Alpha Innotec Heat Pump" {

                luxtronikControllerInstance = softwareSystemInstance luxtronikController
            }
        }

    }

    views {
        systemContext luxtronikBridge {
            include *
            autoLayout
        }

        container luxtronikBridge {
            include *
            autoLayout
        }
                
        component luxtronikBridge.application {
            include *
            autoLayout
        }

        deployment luxtronikBridge "Home Network" {
            include *
            autoLayout
        }
    }

}