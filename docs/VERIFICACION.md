# Verificación de la entrega

- RAR original extraído; los 121 archivos de texto del Repomix coinciden con el contenido original antes de modificarlo. Se conservan los binarios de frontend y su lockfile. Se omiten `.git`, archivos de IDE, credenciales locales, cachés y el Repomix duplicado.
- Comprobadas sintaxis JSON, YAML, XML de Maven, Python y Bash. Los seis contratos JSON son archivos independientes.
- Compiladas las dos clases de reglas con `javac --release 17`; nueve comprobaciones directas exitosas, incluyendo las dos ramas de cada regla y transición inválida.
- Se incluyen pruebas JUnit de contratos y reglas para ejecutar con Maven. No se ejecutaron aquí: el entorno no pudo resolver/descargar Maven desde Maven Central. Tampoco pudo instalarse Vite/npm en modo offline por ausencia de caché. Docker no está disponible en este entorno.
- Pendiente: compilación Maven completa de los tres servicios, compilación frontend, integración real en AWS, pruebas JUnit completas, login Entra, RDS, RabbitMQ, Kafka y exportación de evidencias. No se certifica que el sistema haya sido desplegado ni que obtenga un puntaje concreto antes de realizar esas verificaciones.
- Decisiones: tres grupos independientes; proyección de historial por servicio; outbox Kafka separada de RabbitMQ; un broker sin HA; concurrencia 3 por defecto; rechazo registrado en logs sin DLT; endpoint interno de demo de lag deshabilitado por defecto; no se han incluido contraseñas, tokens ni llaves.
