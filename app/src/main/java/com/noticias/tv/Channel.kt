package com.noticias.tv

data class Channel(
    val id: String,
    val sigla: String,
    val nombre: String,
    val url: String,
    val color: String,
    val colorOscuro: String
)

data class ChannelConfig(
    val titulo: String,
    val canales: List<Channel>
)

object DefaultChannels {
    val CONFIG = ChannelConfig(
        titulo = "NOTICIAS",
        canales = listOf(
            Channel(
                id = "tn",
                sigla = "TN",
                nombre = "TN Noticias",
                url = "https://www.youtube.com/@todonoticias/live",
                color = "#0277BD",
                colorOscuro = "#014B7A"
            ),
            Channel(
                id = "ln",
                sigla = "LN+",
                nombre = "LN+",
                url = "https://www.youtube.com/@lanacion/live",
                color = "#283593",
                colorOscuro = "#17205E"
            ),
            Channel(
                id = "c5n",
                sigla = "C5N",
                nombre = "C5N",
                url = "https://www.youtube.com/@c5n/live",
                color = "#C62828",
                colorOscuro = "#871414"
            ),
            Channel(
                id = "a24",
                sigla = "A24",
                nombre = "A24",
                url = "https://www.youtube.com/@A24com/live",
                color = "#E65100",
                colorOscuro = "#9E3500"
            ),
            Channel(
                id = "canal26",
                sigla = "26",
                nombre = "Canal 26",
                url = "https://www.youtube.com/@canal26/live",
                color = "#00695C",
                colorOscuro = "#004038"
            )
        )
    )
}
