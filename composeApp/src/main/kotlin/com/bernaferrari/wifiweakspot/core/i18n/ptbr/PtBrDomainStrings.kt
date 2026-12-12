package com.bernaferrari.wifiweakspot.core.i18n.ptbr

import com.bernaferrari.wifiweakspot.core.wifi.SIGNAL_CHANGE_DB
import com.bernaferrari.wifiweakspot.core.i18n.DomainStrings
import com.bernaferrari.wifiweakspot.core.lan.DeviceKind

object PtBrDomainStrings : DomainStrings {

    override val signalDisplayBars = "Barras"
    override val qualityExcellentLabel = "Excelente"
    override val qualityExcellentHeadline = "Sinal excelente"
    override val qualityExcellentExplanation = "A conexão com o roteador é forte. O sinal por si só não mede a velocidade da internet."
    override val qualityGoodLabel = "Bom"
    override val qualityGoodHeadline = "Sinal bom"
    override val qualityGoodExplanation = "O sinal recebido do roteador está bom."

    override val qualityFairLabel = "Razoável"
    override val qualityFairHeadline = "Sinal razoável"
    override val qualityFairExplanation = "O sinal é utilizável, mas tolera menos interferência."
    override val qualityWeakLabel = "Fraco"
    override val qualityWeakHeadline = "Ponto fraco"
    override val qualityWeakExplanation = "Um sinal fraco. Compare este local com outro mais próximo do roteador."
    override val qualityDeadZoneLabel = "Sem cobertura"
    override val qualityDeadZoneExplanation = "Muito pouco sinal chega a este ponto."

    override val deviceKindRouter = "Roteador"
    override val deviceKindThisDevice = "Este dispositivo"
    override val deviceKindPhone = "Celular ou tablet"
    override val deviceKindComputer = "Computador"
    override val deviceKindTv = "TV ou streamer"
    override val deviceKindSpeaker = "Alto-falante"
    override val deviceKindPrinter = "Impressora"
    override val deviceKindConsole = "Consola de jogos"
    override val deviceKindCamera = "Câmera"
    override val deviceKindSmartHome = "Dispositivo doméstico inteligente"
    override val deviceKindUnknown = "Dispositivo"
    override val unnamedDevice = "Dispositivo sem nome"

    override fun makerDevice(maker: String, kind: DeviceKind): String = "${kindLabel(kind)} ${maker}"

    private fun kindLabel(kind: DeviceKind): String = when (kind) {
        DeviceKind.Router -> deviceKindRouter
        DeviceKind.ThisPhone -> deviceKindThisDevice
        DeviceKind.Phone -> deviceKindPhone
        DeviceKind.Computer -> deviceKindComputer
        DeviceKind.Tv -> deviceKindTv
        DeviceKind.Speaker -> deviceKindSpeaker
        DeviceKind.Printer -> deviceKindPrinter
        DeviceKind.Console -> deviceKindConsole
        DeviceKind.Camera -> deviceKindCamera
        DeviceKind.SmartHome -> deviceKindSmartHome
        DeviceKind.Unknown -> deviceKindUnknown
    }

    override val verdictGreatHeadline = "O roteador responde rapidamente"
    override val verdictGreatExplanation = "As respostas foram rápidas e constantes."
    override val verdictGoodHeadline = "A resposta do roteador é utilizável"
    override val verdictGoodExplanation = "Algumas respostas foram um pouco lentas ou irregulares."
    override val verdictSlowHeadline = "As respostas do roteador estão atrasadas"
    override val verdictSlowExplanation = "As respostas foram lentas ou irregulares. Tente novamente perto do roteador para comparar."
    override val verdictUnreliableHeadline = "Verificação do roteador inconclusiva"
    override val verdictUnreliableExplanation = "Muitas respostas desapareceram. Alguns roteadores ignoram essas verificações, então tente novamente antes de alterar qualquer coisa."

    override val roomSuggestions = listOf("Sala de estar", "Cozinha", "Quarto", "Escritório", "Quarto das crianças", "Banheiro", "Sala de jantar", "Corredor", "Garagem", "Porão", "Varanda", "Jardim")

    override val coverageNoRooms = "Nenhum cômodo medido ainda"

    override fun coverageWeakInRoom(room: String) = "Sinal Wi-Fi fraco em ${room}"

    override fun coverageWeakInRooms(count: Int) = "Sinal Wi-Fi fraco em ${count} cômodos"

    override fun coverageRoomsCheckedNoneWeak(count: Int) =
        if (count == 1) "1 cômodo verificado, nenhum fraco" else "${count} cômodos medidos, nenhum fraco"

    override fun tipHighBandWeak(room: String, band: String) = "Em ${room}, o dispositivo usou ${band}, uma faixa que perde mais sinal ao atravessar paredes. Se o roteador permitir separar as faixas, 2,4 GHz pode ser mais estável nesse local."

    override fun tipSignalDrop(dropDb: Int, bestRoom: String, worstRoom: String) = "O sinal cai ${dropDb} dB de ${bestRoom} para ${worstRoom}. Tente colocar o roteador em um local mais central e alto e repita as medições nos mesmos pontos."

    override fun tipMultipleAccessPoints(count: Int) =
        "Seu dispositivo usou ${count} pontos de acesso nessas salas, o que pode refletir diferentes bandas ou pontos de acesso. Isto por si só não confirma um roaming confiável."
    override val tipRouterPlacement = "Deixe o roteador dentro de casa, em um local alto e sem obstáculos, longe de micro-ondas, espelhos e aquários."

    override val spotFirstReading = "Primeira medição · meça novamente após fazer uma alteração"

    override val spotDifferentNetwork = "Rede ou local diferente · inicie uma nova comparação"

    override fun spotComparison(deltaDb: Int, accessPointChanged: Boolean, bandChanged: Boolean): String {
        val signal = when {
            deltaDb >= SIGNAL_CHANGE_DB -> "Sinal ${deltaDb} dB mais forte"
            deltaDb <= -SIGNAL_CHANGE_DB -> "Sinal ${-deltaDb} dB mais fraco"
            else -> "Sinal praticamente igual"
        }
        val changed = buildList {
            if (accessPointChanged) add("ponto de acesso alterado")
            if (bandChanged) add("banda mudou")
        }
        return signal + if (changed.isEmpty()) " desde a última verificação" else " · ${changed.joinToString("; ")}"
    }

    override val exportFileChooserTitle = "Exportar arquivo"

    override val lanVpnUnavailable = "A descoberta de dispositivos não está disponível por meio desta conexão VPN. Verifique se a sua VPN permite acesso à rede local ou tente novamente quando estiver desconectada."
    override val lanConnectFirst = "Conecte-se a Wi-Fi ou Ethernet antes de digitalizar dispositivos locais."
    override val lanNotConnected = "Não conectado"

}
