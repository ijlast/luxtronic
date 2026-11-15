workspace extends "../model.dsl" {

    model {

        restApi = container luxtronikBridge "REST API" "HeatPumpController and REST endpoints" "Spring Boot REST"

        haosAdapter = container luxtronikBridge "HAOS Adapter" "Polling service and MQTT publishing" "Spring Boot Scheduled Services"

        protocolLayer = container luxtronikBridge "Protocol Layer" "Socket communication, protocol parsing, parameter mapping and format conversion" "Java / TCP Socket Protocol"

        homeowner -> restApi "Administration, diagnostics and configuration"

        haosAdapter -> restApi "Invokes controller methods to obtain heat pump status"

        restApi -> protocolLayer "Reads and updates heat pump parameters or reads calculations"

        protocolLayer -> luxtronikController "Proprietary Luxtronik protocol"
    }

    views {

        container luxtronikBridge {
            include *
            autoLayout
        }

        theme default
    }
}