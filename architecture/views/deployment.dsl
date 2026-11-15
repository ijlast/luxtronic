workspace extends "../model.dsl" {

    views {

        deployment luxtronikBridge "Home Deployment" {

            deploymentEnvironment "Home Network" {

                deploymentNode "User Devices" {
                    infrastructureNode "Web Browser"
                }

                deploymentNode "Raspberry Pi 4" {

                    description "Dedicated Home Assistant appliance"

                    deploymentNode "Home Assistant OS" {

                        containerInstance homeAssistant

                        deploymentNode "Add-ons" {

                            infrastructureNode "Mosquitto Broker" {
                                description "MQTT broker used for telemetry and Home Assistant discovery"
                            }

                            containerInstance luxtronikBridge
                        }
                    }
                }

                deploymentNode "Alpha Innotec Heat Pump" {

                    description "Connected to the local network using a static IP address"

                    softwareSystemInstance luxtronikController
                }
            }

            autoLayout
        }

        theme default
    }
}