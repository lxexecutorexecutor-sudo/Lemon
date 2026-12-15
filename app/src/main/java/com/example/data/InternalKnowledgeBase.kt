package com.example.data

import com.example.data.local.MessageEntity
import java.text.Normalizer
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sqrt

data class InternalKnowledgeEntry(
    val id: String,
    val title: String,
    val keywords: List<String>,
    val summary: String,
    val keyPoints: List<String>
)

data class InternalAnswer(
    val responseText: String,
    val matchedTopicTitle: String? = null
)

object InternalKnowledgeBase {

    private val entries: List<InternalKnowledgeEntry> = listOf(
        InternalKnowledgeEntry(
            id = "estrella_belen",
            title = "La Estrella de Belén",
            keywords = listOf("estrella de belen", "belen", "reyes magos", "navidad estrella", "conjuncion"),
            summary = "La Estrella de Belén es el símbolo astronómico y tradicional que, según el relato del Evangelio de Mateo, guió a los Reyes Magos hacia Belén tras el nacimiento de Jesús.",
            keyPoints = listOf(
                "En astronomía histórica se ha relacionado con una gran conjunción entre Júpiter y Saturno en la constelación de Piscis alrededor del año 7 a. C.",
                "Otras hipótesis proponen una conjunción brillante entre Júpiter y Venus (año 2 a. C.) o el paso de un cometa o nova visible a simple vista.",
                "En la tradición navideña representa guía, esperanza y se coloca en lo más alto del árbol de Navidad."
            )
        ),
        InternalKnowledgeEntry(
            id = "navidad",
            title = "La Navidad",
            keywords = listOf("navidad", "nochebuena", "santa claus", "papa noel", "arbol de navidad", "villancicos"),
            summary = "La Navidad se celebra cada 25 de diciembre para conmemorar el nacimiento de Jesús y reúne tradiciones culturales, familiares y festivas en todo el mundo.",
            keyPoints = listOf(
                "Sus costumbres combinan raíces cristianas con celebraciones invernales europeas, como el árbol decorado, las luces y el intercambio de regalos.",
                "La Nochebuena (24 de diciembre) suele centrarse en la cena familiar y los villancicos.",
                "En distintas regiones existen figuras tradicionales como Papá Noel, los Reyes Magos o el Niño Jesús."
            )
        ),
        InternalKnowledgeEntry(
            id = "inteligencia_artificial",
            title = "Inteligencia Artificial (IA)",
            keywords = listOf("inteligencia artificial", "ia", "llm", "modelos de lenguaje", "chatbot", "chatgpt"),
            summary = "La Inteligencia Artificial es la rama de la informática que crea sistemas capaces de realizar tareas asociadas a la inteligencia humana, como comprender lenguaje, reconocer patrones, razonar y generar contenido.",
            keyPoints = listOf(
                "El aprendizaje automático (Machine Learning) permite que los modelos mejoren a partir de datos sin programar cada regla manualmente.",
                "Los modelos de lenguaje grandes (LLM) predicen y estructuran texto coherente usando arquitecturas Transformer y mecanismos de atención.",
                "Con formatos compactos como GGUF cuantizado (Q4_K_M o Q8_0), hoy es posible ejecutar modelos directamente en teléfonos sin conexión."
            )
        ),
        InternalKnowledgeEntry(
            id = "machine_learning",
            title = "Aprendizaje Automático y Redes Neuronales",
            keywords = listOf("machine learning", "aprendizaje automatico", "red neuronal", "redes neuronales", "deep learning", "entrenamiento"),
            summary = "El aprendizaje automático (Machine Learning) y las redes neuronales profundas permiten a una computadora aprender representaciones complejas a partir de ejemplos.",
            keyPoints = listOf(
                "Una red neuronal se organiza en capas de nodos conectados mediante pesos ajustables durante el entrenamiento.",
                "El aprendizaje supervisado usa ejemplos etiquetados; el no supervisado descubre patrones ocultos; el aprendizaje por refuerzo aprende mediante recompensas.",
                "La cuantización reduce la precisión numérica de los pesos (por ejemplo de 16 bits a 4 u 8 bits) para ahorrar memoria y acelerar la inferencia móvil."
            )
        ),
        InternalKnowledgeEntry(
            id = "adn_genetica",
            title = "ADN y Genética",
            keywords = listOf("adn", "dna", "genetica", "genes", "cromosomas", "doble helice", "arn"),
            summary = "El ADN (ácido desoxirribonucleico) es la molécula que almacena las instrucciones genéticas necesarias para el desarrollo, funcionamiento y reproducción de los seres vivos.",
            keyPoints = listOf(
                "Tiene forma de doble hélice formada por cuatro bases nitrogenadas: adenina (A), timina (T), citosina (C) y guanina (G).",
                "La adenina siempre se empareja con la timina (A-T) y la citosina con la guanina (C-G).",
                "Los genes son segmentos de ADN que se transcriben a ARN para fabricar proteínas esenciales en cada célula."
            )
        ),
        InternalKnowledgeEntry(
            id = "fotosintesis",
            title = "La Fotosíntesis",
            keywords = listOf("fotosintesis", "clorofila", "plantas", "oxigeno", "dioxido de carbono"),
            summary = "La fotosíntesis es el proceso bioquímico mediante el cual las plantas, algas y algunas bacterias transforman la luz solar, el agua y el dióxido de carbono en glucosa y oxígeno.",
            keyPoints = listOf(
                "Ocurre dentro de los cloroplastos gracias a la clorofila, el pigmento verde que capta la energía luminosa.",
                "Se divide en fase luminosa (captura de luz y liberación de oxígeno) y ciclo de Calvin (fijación de CO2 en azúcares).",
                "Es la base energética de casi todos los ecosistemas terrestres y mantiene el oxígeno atmosférico."
            )
        ),
        InternalKnowledgeEntry(
            id = "sistema_solar",
            title = "El Sistema Solar",
            keywords = listOf("sistema solar", "planetas", "sol", "mercurio", "venus", "tierra", "marte", "jupiter", "saturno", "urano", "neptuno"),
            summary = "El Sistema Solar está formado por el Sol y todos los cuerpos celestes que orbitan a su alrededor, incluidos ocho planetas principales, lunas, asteroides y cometas.",
            keyPoints = listOf(
                "Los cuatro planetas interiores son rocosos: Mercurio, Venus, Tierra y Marte.",
                "Los cuatro exteriores son gigantes gaseosos o helados: Júpiter, Saturno, Urano y Neptuno.",
                "El Sol concentra más del 99.8 % de toda la masa del sistema y genera energía mediante fusión nuclear de hidrógeno en helio."
            )
        ),
        InternalKnowledgeEntry(
            id = "agujeros_negros",
            title = "Agujeros Negros",
            keywords = listOf("agujero negro", "agujeros negros", "horizonte de sucesos", "singularidad", "hawking"),
            summary = "Un agujero negro es una región del espacio-tiempo con una gravedad tan intensa que ni las partículas ni la luz pueden escapar una vez cruzan su horizonte de sucesos.",
            keyPoints = listOf(
                "Los agujeros negros estelares nacen tras el colapso gravitatorio de estrellas muy masivas en forma de supernova.",
                "En el centro de casi todas las grandes galaxias existen agujeros negros supermasivos, como Sagitario A* en la Vía Láctea.",
                "El horizonte de sucesos marca la frontera de no retorno alrededor del agujero negro."
            )
        ),
        InternalKnowledgeEntry(
            id = "relatividad_gravedad",
            title = "Gravedad y Relatividad",
            keywords = listOf("gravedad", "relatividad", "einstein", "newton", "espacio tiempo", "velocidad de la luz"),
            summary = "La gravedad es la interacción fundamental que atrae cuerpos con masa o energía entre sí; Einstein la describió en la relatividad general como la curvatura del espacio-tiempo.",
            keyPoints = listOf(
                "Newton formuló la gravitación universal proporcional al producto de las masas e inversamente proporcional al cuadrado de la distancia.",
                "La relatividad especial (1905) estableció que la velocidad de la luz en el vacío (~299,792 km/s) es constante y dio origen a E = mc².",
                "La relatividad general (1915) predijo los agujeros negros, la desviación gravitacional de la luz y las ondas gravitacionales."
            )
        ),
        InternalKnowledgeEntry(
            id = "atomo_quimica",
            title = "El Átomo y la Materia",
            keywords = listOf("atomo", "electrones", "protones", "neutrones", "tabla periodica", "molecula", "quimica"),
            summary = "El átomo es la unidad básica de un elemento químico y está formado por un núcleo central de protones y neutrones rodeado por una nube de electrones.",
            keyPoints = listOf(
                "El número atómico equivale a la cantidad de protones del núcleo y define de qué elemento se trata.",
                "Los electrones tienen carga negativa, los protones carga positiva y los neutrones son eléctricamente neutros.",
                "Los enlaces covalentes, iónicos y metálicos unen átomos para formar moléculas y materiales."
            )
        ),
        InternalKnowledgeEntry(
            id = "cuerpo_humano",
            title = "El Cerebro y el Corazón Humano",
            keywords = listOf("cerebro", "corazon", "cuerpo humano", "neuronas", "sistema nervioso", "circulacion", "sangre"),
            summary = "El cuerpo humano funciona mediante sistemas coordinados; el cerebro dirige el pensamiento y las señales nerviosas, mientras el corazón bombea sangre oxigenada a cada tejido.",
            keyPoints = listOf(
                "El cerebro adulto contiene alrededor de 86 mil millones de neuronas conectadas mediante sinapsis eléctricas y químicas.",
                "El corazón late unas 100,000 veces al día, impulsando sangre a través de arterias, capilares y venas.",
                "El sistema inmunológico protege al organismo reconociendo y neutralizando virus, bacterias y células dañadas."
            )
        ),
        InternalKnowledgeEntry(
            id = "vacunas_inmunidad",
            title = "Vacunas e Inmunología",
            keywords = listOf("vacuna", "vacunas", "inmunidad", "anticuerpos", "sistema inmunologico", "virus"),
            summary = "Las vacunas entrenan al sistema inmunológico para reconocer patógenos específicos de forma segura antes de sufrir una infección real.",
            keyPoints = listOf(
                "Contienen antígenos debilitados, inactivados o instrucciones genéticas (como ARN mensajero) que estimulan defensas.",
                "Generan células de memoria y anticuerpos capaces de responder rápido ante futuras exposiciones.",
                "Han permitido erradicar la viruela y reducir drásticamente enfermedades como la poliomielitis y el sarampión."
            )
        ),
        InternalKnowledgeEntry(
            id = "energia_renovable",
            title = "Energías Renovables y Clima",
            keywords = listOf("energia renovable", "energia solar", "eolica", "cambio climatico", "calentamiento global", "sostenible"),
            summary = "Las energías renovables provienen de fuentes naturales inagotables a escala humana, como el sol, el viento, el agua y el calor geotérmico, y reducen las emisiones de gases de efecto invernadero.",
            keyPoints = listOf(
                "La energía solar fotovoltaica convierte directamente la radiación solar en electricidad mediante celdas de silicio.",
                "La energía eólica aprovecha las corrientes de aire mediante aerogeneradores de alta eficiencia.",
                "El almacenamiento en baterías y las redes inteligentes son clave para equilibrar producción y demanda."
            )
        ),
        InternalKnowledgeEntry(
            id = "internet_redes",
            title = "Cómo Funciona Internet",
            keywords = listOf("internet", "http", "https", "tcp ip", "dns", "servidor", "navegador", "wifi"),
            summary = "Internet es una red global descentralizada de dispositivos y servidores interconectados que intercambian paquetes de datos mediante protocolos estándar como TCP/IP.",
            keyPoints = listOf(
                "El sistema DNS traduce nombres legibles (como ejemplo.com) en direcciones IP numéricas.",
                "HTTP y HTTPS transportan páginas web y datos de aplicaciones; HTTPS añade cifrado TLS para proteger tu privacidad.",
                "Los datos viajan divididos en pequeños paquetes por fibra óptica, cables submarinos y enlaces inalámbricos."
            )
        ),
        InternalKnowledgeEntry(
            id = "ciberseguridad",
            title = "Ciberseguridad y Cifrado",
            keywords = listOf("ciberseguridad", "cifrado", "contraseña", "phishing", "malware", "seguridad informatica", "hash"),
            summary = "La ciberseguridad protege sistemas, redes y datos personales frente a accesos no autorizados, fraudes y software malicioso.",
            keyPoints = listOf(
                "El cifrado simétrico (AES) y asimétrico (RSA/ECC) garantizan confidencialidad e identidad en las comunicaciones.",
                "Usar contraseñas únicas y autenticación en dos pasos (2FA) bloquea la mayoría de robos de cuenta.",
                "Desconfiar de enlaces urgentes o desconocidos previene ataques de phishing e ingeniería social."
            )
        ),
        InternalKnowledgeEntry(
            id = "computacion_cuantica",
            title = "Computación Cuántica",
            keywords = listOf("computacion cuantica", "cuantica", "qubit", "qubits", "superposicion", "entrelazamiento"),
            summary = "La computación cuántica utiliza principios de la mecánica cuántica para procesar información mediante qubits capaces de encontrarse en superposición y entrelazamiento.",
            keyPoints = listOf(
                "Mientras un bit clásico vale 0 o 1, un qubit puede representar una combinación coherente de ambos estados.",
                "Es especialmente prometedora para simulación molecular, optimización combinatoria y criptografía post-cuántica.",
                "Requiere aislar los qubits del ruido térmico y electromagnético para evitar errores de decoherencia."
            )
        ),
        InternalKnowledgeEntry(
            id = "bases_de_datos",
            title = "Bases de Datos SQL y NoSQL",
            keywords = listOf("base de datos", "bases de datos", "sql", "nosql", "sqlite", "room", "mysql", "postgresql"),
            summary = "Una base de datos organiza información estructurada o semiestructurada para consultarla, actualizarla y preservarla de forma rápida y segura.",
            keyPoints = listOf(
                "Las bases relacionales (SQL como PostgreSQL, MySQL o SQLite) usan tablas, filas, claves primarias y transacciones ACID.",
                "Las bases NoSQL (documentos, clave-valor o grafos) priorizan esquemas flexibles y escalado horizontal.",
                "En Android, Room ofrece una capa segura sobre SQLite con verificación de consultas en tiempo de compilación."
            )
        ),
        InternalKnowledgeEntry(
            id = "git_versiones",
            title = "Git y Control de Versiones",
            keywords = listOf("git", "github", "commit", "branch", "rama", "merge", "pull request"),
            summary = "Git es un sistema distribuido de control de versiones que registra el historial completo de cambios de un proyecto de software.",
            keyPoints = listOf(
                "Un `commit` guarda una instantánea verificable del código junto a un mensaje descriptivo.",
                "Las ramas (`branch`) permiten desarrollar funciones o corregir errores sin romper la rama principal (`main`).",
                "Con `merge` o `rebase` integras cambios entre ramas y resuelves conflictos de forma ordenada."
            )
        ),
        InternalKnowledgeEntry(
            id = "android_compose",
            title = "Android, Kotlin y Jetpack Compose",
            keywords = listOf("android", "kotlin", "jetpack compose", "viewmodel", "coroutines", "material 3"),
            summary = "Kotlin es el lenguaje oficial principal de Android y Jetpack Compose es el kit moderno de interfaz declarativa basado en funciones composables.",
            keyPoints = listOf(
                "En Jetpack Compose la UI reacciona automáticamente a cambios de estado (`StateFlow`, `remember`, `collectAsStateWithLifecycle`).",
                "Las corrutinas de Kotlin facilitan tareas asíncronas en hilos secundarios sin bloquear la interfaz.",
                "El patrón MVVM separa la vista declarativa (`Composable`) del estado y lógica de negocio (`ViewModel` + `Repository`)."
            )
        ),
        InternalKnowledgeEntry(
            id = "imperio_romano",
            title = "El Imperio Romano",
            keywords = listOf("imperio romano", "roma", "julio cesar", "augusto", "coliseo", "gladiadores"),
            summary = "El Imperio Romano fue una de las civilizaciones más influyentes de la Antigüedad, dominando el Mediterráneo y gran parte de Europa desde el 27 a. C. hasta la caída de Occidente en el 476 d. C.",
            keyPoints = listOf(
                "Su legado incluye el derecho romano, las lenguas romances (como el español), calzadas, acueductos y urbanismo.",
                "Augusto fue el primer emperador tras el fin de la República romana.",
                "El Imperio Romano de Oriente (Imperio Bizantino) perduró casi mil años más hasta 1453."
            )
        ),
        InternalKnowledgeEntry(
            id = "renacimiento",
            title = "El Renacimiento",
            keywords = listOf("renacimiento", "leonardo da vinci", "miguel angel", "humanismo", "galileo"),
            summary = "El Renacimiento fue un movimiento cultural, artístico y científico surgido en Italia entre los siglos XIV y XVI que impulsó el humanismo y la observación racional de la naturaleza.",
            keyPoints = listOf(
                "Figuras como Leonardo da Vinci, Miguel Ángel y Rafael revolucionaron la pintura, escultura y anatomía.",
                "La imprenta de Gutenberg aceleró la difusión de libros y conocimiento por toda Europa.",
                "Sentó las bases de la revolución científica moderna junto a Copérnico y Galileo Galilei."
            )
        ),
        InternalKnowledgeEntry(
            id = "revolucion_industrial",
            title = "La Revolución Industrial",
            keywords = listOf("revolucion industrial", "maquina de vapor", "james watt", "fabricas", "ferrocarril"),
            summary = "La Revolución Industrial transformó las economías agrarias y artesanales en sociedades mecanizadas e industriales a partir de mediados del siglo XVIII en Gran Bretaña.",
            keyPoints = listOf(
                "La máquina de vapor perfeccionada por James Watt impulsó fábricas, minas, barcos y ferrocarriles.",
                "Generó un rápido crecimiento urbano, nuevas profesiones y profundos cambios laborales y sociales.",
                "Oleadas posteriores introdujeron la electricidad, el motor de combustión, la electrónica y la automatización digital."
            )
        ),
        InternalKnowledgeEntry(
            id = "antiguo_egipto",
            title = "El Antiguo Egipto",
            keywords = listOf("egipto", "piramides", "faraones", "jeroglificos", "nilo", "tutankamon"),
            summary = "El Antiguo Egipto floreció a lo largo del río Nilo durante más de tres milenios gracias a su agricultura de inundación, arquitectura monumental y escritura jeroglífica.",
            keyPoints = listOf(
                "Las pirámides de Guiza fueron construidas durante el Imperio Antiguo como tumbas reales.",
                "La piedra de Rosetta permitió descifrar los jeroglíficos en el siglo XIX.",
                "Desarrollaron notables conocimientos de geometría, medicina, astronomía y calendario solar de 365 días."
            )
        ),
        InternalKnowledgeEntry(
            id = "tecnicas_estudio",
            title = "Técnicas Efectivas de Estudio",
            keywords = listOf("estudiar", "estudio", "pomodoro", "memoria", "aprender", "concentracion"),
            summary = "Las técnicas de estudio basadas en evidencia combinan práctica activa, repetición espaciada y bloques cortos de enfoque para recordar mejor con menos horas.",
            keyPoints = listOf(
                "Técnica Pomodoro: trabaja 25 minutos sin distracciones y descansa 5 minutos; tras 4 ciclos descansa 15–20 minutos.",
                "Recuerdo activo (Active Recall): cierra los apuntes e intenta explicar o escribir el tema con tus propias palabras.",
                "Repetición espaciada: repasa a los 1, 3, 7 y 21 días para consolidar la memoria a largo plazo."
            )
        ),
        InternalKnowledgeEntry(
            id = "correo_profesional",
            title = "Cómo Redactar un Correo Profesional",
            keywords = listOf("correo", "email", "redactar correo", "carta formal", "solicitud"),
            summary = "Un buen correo profesional es breve, directo y amable, con un asunto claro, saludo adecuado, propósito en el primer párrafo y cierre cortés.",
            keyPoints = listOf(
                "Asunto específico: resume el motivo en 5–8 palabras (ej. 'Confirmación de reunión – Jueves 10:00').",
                "Estructura: Saludo → Contexto breve → Solicitud o acción esperada → Despedida.",
                "Revisa fechas, nombres y archivos adjuntos antes de pulsar enviar."
            )
        )
    )

    fun buildPromptContext(rawPrompt: String): String {
        val match = findBestEntry(rawPrompt) ?: return ""
        return buildString {
            append("\n\n[Base de conocimiento interna]\n")
            append("Tema: ").append(match.title).append('\n')
            append(match.summary).append('\n')
            match.keyPoints.forEach { pt ->
                append("- ").append(pt).append('\n')
            }
            append("Usa estos datos como conocimiento propio y respóndelo con naturalidad en español.")
        }
    }

    fun generateSmartAnswer(
        rawPrompt: String,
        priorMessages: List<MessageEntity> = emptyList(),
        attachments: List<ChatAttachment> = emptyList()
    ): InternalAnswer {
        val trimmed = rawPrompt.trim()
        val norm = normalize(trimmed)

        // 1. Follow-up refinement of previous assistant message
        val lastAssistant = priorMessages.lastOrNull { it.role == "assistant" && it.content.isNotBlank() }
        if (lastAssistant != null && isFollowUpRequest(norm)) {
            return InternalAnswer(
                responseText = buildFollowUpResponse(norm, lastAssistant.content),
                matchedTopicTitle = "Seguimiento"
            )
        }

        // 2. Attachments inspection if user attached files/images
        if (attachments.isNotEmpty()) {
            return InternalAnswer(
                responseText = buildAttachmentAnswer(trimmed, attachments),
                matchedTopicTitle = "Archivos adjuntos"
            )
        }

        // 3. Math & conversions
        tryEvaluateMathOrConversion(trimmed)?.let { mathAnswer ->
            return InternalAnswer(responseText = mathAnswer, matchedTopicTitle = "Cálculo")
        }

        // 4. Programming & live-preview code generation
        tryBuildCodeAnswer(trimmed, norm)?.let { codeAnswer ->
            return InternalAnswer(responseText = codeAnswer, matchedTopicTitle = "Programación")
        }

        // 5. Greetings / identity / capabilities
        if (isGreeting(norm)) {
            return InternalAnswer(
                responseText = buildString {
                    append("¡Hola! Soy **Lumen AI**. Estoy listo para ayudarte ahora mismo, con o sin internet.\n\n")
                    append("Puedes pedirme:\n")
                    append("- Explicaciones claras de ciencia, historia, tecnología o temas generales\n")
                    append("- Código limpio en **CSS puro**, **HTML**, **Java**, **Kotlin** o **JavaScript** con vista previa\n")
                    append("- Cálculos matemáticos, conversiones, resúmenes y redacción de textos")
                }
            )
        }

        if (norm.contains("quien eres") || norm.contains("que puedes hacer") || norm.contains("como funcionas")) {
            return InternalAnswer(
                responseText = buildString {
                    append("Soy **Lumen AI**, tu asistente inteligente todo en uno.\n\n")
                    append("> Combino conocimiento integrado dentro de la app con soporte para modelos locales GGUF (145 MB y 491 MB) y actualización automática cuando estás en línea.\n\n")
                    append("¿Sobre qué tema o proyecto te gustaría empezar?")
                }
            )
        }

        // 6. Curated internal encyclopedia
        findBestEntry(trimmed)?.let { entry ->
            return InternalAnswer(
                responseText = formatEntry(entry),
                matchedTopicTitle = entry.title
            )
        }

        // 7. Helpful structured fallback
        return InternalAnswer(
            responseText = buildThoughtfulFallback(trimmed)
        )
    }

    fun formatEntry(entry: InternalKnowledgeEntry): String = buildString {
        append("### ${entry.title}\n\n")
        append(entry.summary)
        if (entry.keyPoints.isNotEmpty()) {
            append("\n\n**Puntos clave:**\n")
            entry.keyPoints.forEach { point ->
                append("- $point\n")
            }
        }
    }.trim()

    fun findBestEntry(rawQuery: String): InternalKnowledgeEntry? {
        val normQuery = normalize(rawQuery)
        if (normQuery.length < 2) return null
        val queryTokens = normQuery.split(" ").filter { it.length >= 3 }.toSet()

        var best: InternalKnowledgeEntry? = null
        var bestScore = 0

        for (entry in entries) {
            var score = 0
            val normTitle = normalize(entry.title)
            if (normQuery.contains(normTitle)) score += 12
            for (kw in entry.keywords) {
                val nkw = normalize(kw)
                if (normQuery == nkw) {
                    score += 20
                } else if (normQuery.contains(nkw)) {
                    score += 10
                } else {
                    val kwTokens = nkw.split(" ").filter { it.length >= 3 }
                    val overlap = kwTokens.count { it in queryTokens }
                    if (overlap > 0 && overlap == kwTokens.size) score += 7
                    else if (overlap > 0) score += overlap * 3
                }
            }
            if (score > bestScore) {
                bestScore = score
                best = entry
            }
        }
        return if (bestScore >= 6) best else null
    }

    private fun isGreeting(norm: String): Boolean {
        val greetings = setOf(
            "hola", "hola!", "buenas", "buenos dias", "buenas tardes", "buenas noches",
            "hey", "que tal", "saludos", "hola lumen", "como estas"
        )
        return norm in greetings || norm.startsWith("hola ")
    }

    private fun isFollowUpRequest(norm: String): Boolean {
        val cues = listOf(
            "explicalo mas simple", "mas simple", "mas corto", "resumelo", "resumen",
            "dame un ejemplo", "ejemplo", "profundiza", "detalla mas", "traducelo",
            "en ingles", "mejoralo", "agregar animacion", "explicar codigo", "paso a paso"
        )
        return cues.any { norm.contains(it) } && norm.length <= 65
    }

    private fun buildFollowUpResponse(norm: String, previousContent: String): String {
        val cleanPrev = previousContent
            .replace(Regex("<think>[\\s\\S]*?</think>"), "")
            .trim()

        return when {
            norm.contains("mas simple") || norm.contains("mas corto") || norm.contains("resum") -> {
                val sentences = cleanPrev
                    .replace(Regex("```[\\s\\S]*?```"), "[bloque de código]")
                    .replace(Regex("^#+\\s*", RegexOption.MULTILINE), "")
                    .split(Regex("(?<=[.!?])\\s+"))
                    .filter { it.isNotBlank() }
                val summary = sentences.take(3).joinToString(" ").ifBlank { cleanPrev.take(280) }
                "### En pocas palabras\n\n$summary"
            }
            norm.contains("ejemplo") -> {
                if (cleanPrev.contains("```")) {
                    """
                    Aquí tienes una variación práctica aplicada:

                    ```css
                    .tarjeta-lumen {
                      padding: 20px;
                      border-radius: 18px;
                      background: linear-gradient(135deg, #10a37f, #14532d);
                      color: #ffffff;
                      box-shadow: 0 12px 28px rgba(16, 163, 127, 0.28);
                      transition: transform 0.25s ease;
                    }
                    .tarjeta-lumen:hover {
                      transform: translateY(-4px);
                    }
                    ```
                    """.trimIndent()
                } else {
                    "### Ejemplo práctico\n\nImagina aplicarlo paso a paso en un caso cotidiano:\n\n1. **Identifica la idea central** del tema anterior.\n2. **Aplícala en una situación real** dividiendo el problema en partes pequeñas.\n3. **Verifica el resultado** comparando el antes y el después.\n\nSi quieres un ejemplo específico sobre un área concreta, dime cuál prefieres."
                }
            }
            else -> {
                """
                ### Detalle paso a paso

                1. **Idea base:** ${cleanPrev.lineSequence().firstOrNull { it.isNotBlank() && !it.startsWith("#") }?.take(160) ?: "Organizar el concepto principal con claridad."}
                2. **Cómo aplicarlo:** Descompón el objetivo en tareas concretas y verificables.
                3. **Siguiente paso:** Dime qué parte quieres ampliar o convertir en código o plantilla.
                """.trimIndent()
            }
        }
    }

    private fun buildAttachmentAnswer(prompt: String, attachments: List<ChatAttachment>): String {
        val sb = StringBuilder()
        sb.append("### Análisis de tus archivos\n\n")
        attachments.forEach { att ->
            sb.append("- **${att.displayName}** (${att.summary})\n")
            if (!att.textExcerpt.isNullOrBlank()) {
                sb.append("\n> ${att.textExcerpt.take(400).replace("\n", "\n> ")}\n\n")
            }
        }
        if (prompt.isNotBlank()) {
            sb.append("\nSobre tu consulta (*\"${prompt.take(120)}\"*): ya tengo el contenido listo para trabajar con él. ")
            sb.append("Activa el modelo local en **Modelos** si deseas procesamiento neuronal completo sin conexión sobre archivos extensos.")
        }
        return sb.toString().trim()
    }

    internal fun tryEvaluateMathOrConversion(raw: String): String? {
        val lower = raw.lowercase(Locale.getDefault()).trim()

        // Percentage: "15% de 800"
        Regex("""(\d+(?:[.,]\d+)?)\s*%\s*(?:de|of)\s*(\d+(?:[.,]\d+)?)""")
            .find(lower)?.let { match ->
                val pct = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return@let
                val base = match.groupValues[2].replace(',', '.').toDoubleOrNull() ?: return@let
                val result = (pct / 100.0) * base
                return "<think>Calculando el $pct% de $base: ($pct / 100) × $base = ${formatNum(result)}</think>\n" +
                    "El **${formatNum(pct)}%** de **${formatNum(base)}** es **${formatNum(result)}**."
            }

        // Square root: "raiz de 144" / "raíz cuadrada de 144"
        Regex("""ra[ií]z(?:\s+cuadrada)?\s+de\s+(\d+(?:[.,]\d+)?)""")
            .find(lower)?.let { match ->
                val value = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return@let
                if (value >= 0) {
                    val res = sqrt(value)
                    return "<think>Calculando √$value = ${formatNum(res)}</think>\n" +
                        "La raíz cuadrada de **${formatNum(value)}** es **${formatNum(res)}**."
                }
            }

        // Temperature C <-> F
        Regex("""(-?\d+(?:[.,]\d+)?)\s*°?\s*([cf])\s+(?:a|en|to)\s+°?\s*([cf])\b""")
            .find(lower)?.let { match ->
                val value = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return@let
                val from = match.groupValues[2]
                val to = match.groupValues[3]
                if (from == "c" && to == "f") {
                    val res = value * 9.0 / 5.0 + 32.0
                    return "**${formatNum(value)} °C** equivalen a **${formatNum(res)} °F**."
                } else if (from == "f" && to == "c") {
                    val res = (value - 32.0) * 5.0 / 9.0
                    return "**${formatNum(value)} °F** equivalen a **${formatNum(res)} °C**."
                }
            }

        // Direct arithmetic expression (only digits, spaces, + - * x / ^ ( ) .)
        val cleanedExpr = lower
            .replace(Regex("""^(?:cu[aá]nto es|calcula|resuelve|resultado de)\s*"""), "")
            .replace("×", "*")
            .replace("÷", "/")
            .replace("?", "")
            .replace("¿", "")
            .trim()
        if (cleanedExpr.matches(Regex("""[0-9+\-*/^().\s]{3,60}""")) &&
            cleanedExpr.any { it in "+-*/^" } &&
            cleanedExpr.any { it.isDigit() }
        ) {
            val result = evaluateArithmetic(cleanedExpr)
            if (result != null && result.isFinite()) {
                return "<think>Evaluando expresión aritmética: $cleanedExpr = ${formatNum(result)}</think>\n" +
                    "El resultado de `$cleanedExpr` es **${formatNum(result)}**."
            }
        }
        return null
    }

    private fun tryBuildCodeAnswer(raw: String, norm: String): String? {
        val asksCode = norm.contains("css") || norm.contains("html") || norm.contains("java") ||
            norm.contains("javascript") || norm.contains("kotlin") || norm.contains("python") ||
            norm.contains("codigo") || norm.contains("programa") || norm.contains("cuadrado") ||
            norm.contains("tarjeta") || norm.contains("boton")

        if (!asksCode) return null

        // Pure CSS
        if ((norm.contains("css") || norm.contains("cuadrado")) &&
            !norm.contains("html") && !norm.contains("java") && !norm.contains("pagina")
        ) {
            val isChristmas = norm.contains("navidad") || norm.contains("navideno") || norm.contains("fiesta")
            val bg = if (isChristmas) {
                "linear-gradient(135deg, #b91c1c, #15803d, #d97706)"
            } else {
                "linear-gradient(135deg, #10a37f, #0e7490)"
            }
            return """
                <think>Generando CSS puro limpio sin etiquetas HTML para vista previa directa.</think>
                Aquí tienes el estilo en **CSS puro** listo para ver en vista previa:

                ```css
                .cuadrado-animado {
                  width: 140px;
                  height: 140px;
                  border-radius: 24px;
                  background: $bg;
                  background-size: 200% 200%;
                  box-shadow: 0 16px 34px rgba(16, 163, 127, 0.30);
                  animation: brilloNavidad 3.2s ease-in-out infinite;
                }

                @keyframes brilloNavidad {
                  0%, 100% {
                    transform: scale(1) rotate(0deg);
                    background-position: 0% 50%;
                  }
                  50% {
                    transform: scale(1.08) rotate(6deg);
                    background-position: 100% 50%;
                  }
                }
                ```
            """.trimIndent()
        }

        // HTML + CSS card/page
        if (norm.contains("html")) {
            return """
                <think>Creando estructura HTML5 moderna con diseño adaptable y tarjeta interactiva.</think>
                Aquí tienes una tarjeta moderna lista para previsualizar:

                ```html
                <!DOCTYPE html>
                <html lang="es">
                <head>
                  <meta charset="UTF-8" />
                  <style>
                    body {
                      font-family: system-ui, sans-serif;
                      display: grid;
                      place-items: center;
                      min-height: 100vh;
                      margin: 0;
                      background: #f8fafc;
                    }
                    .card {
                      width: 280px;
                      padding: 24px;
                      border-radius: 20px;
                      background: #ffffff;
                      border: 1px solid #e2e8f0;
                      box-shadow: 0 14px 30px rgba(15, 23, 42, 0.08);
                    }
                    .badge {
                      display: inline-block;
                      padding: 4px 10px;
                      border-radius: 999px;
                      font-size: 12px;
                      font-weight: 600;
                      background: #ecfdf5;
                      color: #047857;
                    }
                    .btn {
                      margin-top: 14px;
                      width: 100%;
                      padding: 10px 14px;
                      border: 0;
                      border-radius: 12px;
                      background: #10a37f;
                      color: #ffffff;
                      font-weight: 600;
                      cursor: pointer;
                    }
                  </style>
                </head>
                <body>
                  <article class="card">
                    <span class="badge">Lumen UI</span>
                    <h2>Tarjeta Moderna</h2>
                    <p>Diseño limpio, adaptable y listo para usar en tus proyectos web.</p>
                    <button class="btn">Explorar</button>
                  </article>
                </body>
                </html>
                ```
            """.trimIndent()
        }

        // Java console app (works with built-in Java preview/console runner!)
        if (norm.contains("java") && !norm.contains("javascript")) {
            return """
                <think>Escribiendo clase Java completa y ejecutable con bucle for y salida en consola.</think>
                Aquí tienes un programa completo en **Java**:

                ```java
                public class ContadorLumen {
                    public static void main(String[] args) {
                        String mensaje = "Lumen AI activo";
                        System.out.println(mensaje);

                        for (int i = 1; i <= 5; i++) {
                            int cuadrado = i * i;
                            System.out.println("Paso " + i + " -> cuadrado = " + cuadrado);
                        }
                    }
                }
                ```
            """.trimIndent()
        }

        // Kotlin
        if (norm.contains("kotlin")) {
            return """
                ```kotlin
                fun main() {
                    val tareas = listOf("Diseñar interfaz", "Probar lógica", "Publicar versión")
                    tareas.forEachIndexed { indice, tarea ->
                        println("${'$'}{indice + 1}. ${'$'}tarea")
                    }
                }
                ```
            """.trimIndent()
        }

        // JavaScript
        if (norm.contains("javascript") || norm.contains(" js ")) {
            return """
                ```javascript
                const saludar = (nombre) => `Hola, ${'$'}{nombre}. ¡Bienvenido a Lumen AI!`;

                for (let paso = 1; paso <= 3; paso++) {
                  console.log(`Paso ${'$'}{paso}: ${'$'}{saludar("creador")}`);
                }
                ```
            """.trimIndent()
        }

        // Python
        if (norm.contains("python")) {
            return """
                ```python
                def resumen_numeros(lista):
                    total = sum(lista)
                    promedio = total / len(lista)
                    return total, promedio

                datos = [12, 18, 25, 30]
                total, promedio = resumen_numeros(datos)
                print(f"Total: {total} | Promedio: {promedio:.2f}")
                ```
            """.trimIndent()
        }

        return null
    }

    private fun buildThoughtfulFallback(prompt: String): String {
        val clean = prompt.trim().take(120)
        return buildString {
            append("Sobre **\"$clean\"**:\n\n")
            append("Puedo ayudarte a desarrollarlo mejor si me das un poco más de contexto o si eliges cómo prefieres la respuesta:\n\n")
            append("- **Explicación clara:** dime qué concepto puntual quieres entender.\n")
            append("- **Código listo:** indica el lenguaje (`CSS`, `HTML`, `Java`, `Kotlin`, `JavaScript` o `Python`).\n")
            append("- **Redacción o resumen:** pega el texto o adjunta el archivo con `+`.\n\n")
            append("> Consejo: si descargas un modelo local en **Modelos** (desde **145 MB**), podrás mantener conversaciones largas con generación libre 100 % sin conexión.")
        }
    }

    private class ArithmeticParser(private val str: String) {
        private var pos = 0

        private fun peek(): Char? = if (pos < str.length) str[pos] else null

        fun parseAll(): Double? {
            val res = parseExpr()
            return if (pos != str.length) null else res
        }

        private fun parseExpr(): Double {
            var value = parseTerm()
            while (true) {
                when (peek()) {
                    '+' -> {
                        pos++
                        value += parseTerm()
                    }
                    '-' -> {
                        pos++
                        value -= parseTerm()
                    }
                    else -> return value
                }
            }
        }

        private fun parseTerm(): Double {
            var value = parseFactor()
            while (true) {
                when (peek()) {
                    '*' -> {
                        pos++
                        value *= parseFactor()
                    }
                    '/' -> {
                        pos++
                        val denom = parseFactor()
                        if (denom == 0.0) return Double.NaN
                        value /= denom
                    }
                    else -> return value
                }
            }
        }

        private fun parseFactor(): Double {
            val ch = peek()
            if (ch == '+') {
                pos++
                return parseFactor()
            }
            if (ch == '-') {
                pos++
                return -parseFactor()
            }
            if (ch == '(') {
                pos++
                val inside = parseExpr()
                if (peek() == ')') pos++
                return inside
            }
            val start = pos
            while (peek()?.let { it.isDigit() || it == '.' } == true) {
                pos++
            }
            val num = str.substring(start, pos).toDouble()
            if (peek() == '^') {
                pos++
                return num.pow(parseFactor())
            }
            return num
        }
    }

    private fun evaluateArithmetic(expr: String): Double? {
        return runCatching {
            ArithmeticParser(expr.replace(" ", "")).parseAll()
        }.getOrNull()
    }

    private fun formatNum(value: Double): String {
        val rounded = value.roundToLong()
        return if (kotlin.math.abs(value - rounded) < 1e-9) {
            rounded.toString()
        } else {
            String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
        }
    }

    private fun normalize(text: String): String {
        val decomposed = Normalizer.normalize(text.lowercase(Locale.getDefault()), Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
