workspace extends "../model.dsl" {

    model {

        heatPumpController = component restApi "HeatPumpController"
            "REST endpoints for reading calculations, parameters and updating settings"
            "Spring MVC Controller"

        heatPumpSocketWrapper = component restApi "HeatPumpSocketWrapper"
            "TCP socket communication with the Luxtronik Controller"
            "Java TCP Client"

        formatConverter = component restApi "FormatConverter"
            "Converts protocol values to and from human-readable representations"
            "Converter Pattern"

        calculations = component restApi "Calculations"
            "Calculation definitions and metadata"
            "Java Enum"

        parameters = component restApi "Parameters"
            "Parameter definitions and metadata"
            "Java Enum"

        heatPumpController -> heatPumpSocketWrapper
            "Reads and writes heat pump data"

        heatPumpController -> formatConverter
            "Uses"

        heatPumpController -> calculations
            "Uses"

        heatPumpController -> parameters
            "Uses"

        heatPumpSocketWrapper -> luxtronikController
            "Proprietary Luxtronik protocol"
    }

    views {

        component restApi {
            include *
            autoLayout
        }

        theme default
    }
}