package cl.rutaexpress.envios.service;

import cl.rutaexpress.envios.validation.NormalizadorRut;
import cl.rutaexpress.envios.client.CatalogoClient;
import cl.rutaexpress.envios.config.RabbitMQConfig;
import cl.rutaexpress.envios.dto.*;
import cl.rutaexpress.envios.dto.catalogo.CotizacionCatalogoRequest;
import cl.rutaexpress.envios.dto.catalogo.CotizacionCatalogoResponse;
import cl.rutaexpress.envios.dto.catalogo.ServicioCatalogoResumen;
import cl.rutaexpress.envios.dto.catalogo.SucursalCatalogoResumen;
import cl.rutaexpress.envios.entity.Comuna;
import cl.rutaexpress.envios.entity.Envio;
import cl.rutaexpress.envios.entity.EstadoEnvio;
import cl.rutaexpress.envios.entity.InstantaneaPrecio;
import cl.rutaexpress.envios.entity.Medidas;
import cl.rutaexpress.envios.entity.Region;
import cl.rutaexpress.envios.exception.AceptacionRequiereEndpointException;
import cl.rutaexpress.envios.entity.MotivoCancelacion;
import cl.rutaexpress.envios.exception.CancelacionRequiereEndpointException;
import cl.rutaexpress.envios.exception.EnvioNoCancelableException;
import cl.rutaexpress.envios.exception.ParametroInvalidoException;
import java.util.EnumSet;
import java.util.Set;
import cl.rutaexpress.envios.exception.AccesoDenegadoException;
import cl.rutaexpress.envios.exception.CatalogoNoDisponibleException;
import cl.rutaexpress.envios.exception.ComunaNoEncontradaException;
import cl.rutaexpress.envios.exception.EnvioBloqueadoException;
import cl.rutaexpress.envios.exception.EnvioNoEncontradoException;
import cl.rutaexpress.envios.exception.EnvioSinPrecioFinalException;
import cl.rutaexpress.envios.exception.EnvioSinServicioException;
import cl.rutaexpress.envios.exception.TransicionEstadoInvalidaException;
import cl.rutaexpress.envios.publisher.PublicadorKafkaEnvios;
import cl.rutaexpress.envios.publisher.PublicadorRabbitMQ;
import cl.rutaexpress.envios.repository.ComunaRepository;
import cl.rutaexpress.envios.repository.EnvioRepository;
import cl.rutaexpress.envios.entity.TicketPicking;
import cl.rutaexpress.envios.entity.ZonaPicking;
import cl.rutaexpress.envios.entity.ZonaPickingRegion;
import cl.rutaexpress.envios.repository.RegionRepository;
import cl.rutaexpress.envios.repository.TicketPickingRepository;
import cl.rutaexpress.envios.repository.ZonaPickingRegionRepository;
import cl.rutaexpress.envios.security.PoliticaAcceso;
import cl.rutaexpress.envios.security.UsuarioActual;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@Transactional(readOnly = true)
public class EnvioService {

    private static final Logger log = LoggerFactory.getLogger(EnvioService.class);

    private static final int MAX_INTENTOS_CODIGO = 5;

    private final EnvioRepository envioRepository;
    private final ComunaRepository comunaRepository;
    private final RegionRepository regionRepository;
    private final GeneradorCodigoSeguimiento generadorCodigoSeguimiento;
    private final NormalizadorDireccion normalizadorDireccion;
    private final CatalogoClient catalogoClient;
    private final PublicadorRabbitMQ publicadorRabbitMQ;
    private final PublicadorKafkaEnvios publicadorKafkaEnvios;
    private final PoliticaAcceso politicaAcceso;
    private final ConsultaCatalogoPublico consultaCatalogoPublico;
    private final TicketPickingRepository ticketPickingRepository;
    private final ZonaPickingRegionRepository zonaPickingRegionRepository;

    @Autowired
    public EnvioService(
            EnvioRepository envioRepository,
            ComunaRepository comunaRepository,
            RegionRepository regionRepository,
            GeneradorCodigoSeguimiento generadorCodigoSeguimiento,
            NormalizadorDireccion normalizadorDireccion,
            CatalogoClient catalogoClient,
            PublicadorRabbitMQ publicadorRabbitMQ,
            PublicadorKafkaEnvios publicadorKafkaEnvios,
            PoliticaAcceso politicaAcceso,
            ConsultaCatalogoPublico consultaCatalogoPublico,
            TicketPickingRepository ticketPickingRepository,
            ZonaPickingRegionRepository zonaPickingRegionRepository) {
        this.envioRepository = envioRepository;
        this.comunaRepository = comunaRepository;
        this.regionRepository = regionRepository;
        this.generadorCodigoSeguimiento = generadorCodigoSeguimiento;
        this.normalizadorDireccion = normalizadorDireccion;
        this.catalogoClient = catalogoClient;
        this.publicadorRabbitMQ = publicadorRabbitMQ;
        this.publicadorKafkaEnvios = publicadorKafkaEnvios;
        this.politicaAcceso = politicaAcceso;
        this.consultaCatalogoPublico = consultaCatalogoPublico;
        this.ticketPickingRepository = ticketPickingRepository;
        this.zonaPickingRegionRepository = zonaPickingRegionRepository;
    }

    public EnvioService(
            EnvioRepository envioRepository,
            ComunaRepository comunaRepository,
            RegionRepository regionRepository,
            GeneradorCodigoSeguimiento generadorCodigoSeguimiento,
            NormalizadorDireccion normalizadorDireccion,
            CatalogoClient catalogoClient,
            PublicadorRabbitMQ publicadorRabbitMQ,
            PublicadorKafkaEnvios publicadorKafkaEnvios,
            ConsultaCatalogoPublico consultaCatalogoPublico,
            TicketPickingRepository ticketPickingRepository,
            ZonaPickingRegionRepository zonaPickingRegionRepository) {
        this(
                envioRepository,
                comunaRepository,
                regionRepository,
                generadorCodigoSeguimiento,
                normalizadorDireccion,
                catalogoClient,
                publicadorRabbitMQ,
                publicadorKafkaEnvios,
                new PoliticaAcceso(),
                consultaCatalogoPublico,
                ticketPickingRepository,
                zonaPickingRegionRepository
        );
    }

    public EnvioService(
            EnvioRepository envioRepository,
            ComunaRepository comunaRepository,
            RegionRepository regionRepository,
            GeneradorCodigoSeguimiento generadorCodigoSeguimiento,
            NormalizadorDireccion normalizadorDireccion,
            CatalogoClient catalogoClient,
            PublicadorRabbitMQ publicadorRabbitMQ,
            PublicadorKafkaEnvios publicadorKafkaEnvios,
            ConsultaCatalogoPublico consultaCatalogoPublico) {
        this(
                envioRepository,
                comunaRepository,
                regionRepository,
                generadorCodigoSeguimiento,
                normalizadorDireccion,
                catalogoClient,
                publicadorRabbitMQ,
                publicadorKafkaEnvios,
                new PoliticaAcceso(),
                consultaCatalogoPublico,
                null,
                null
        );
    }

    @Transactional
    public EnvioResponse crear(CrearEnvioRequest request, UsuarioActual usuario) {
        if (usuario == null) {
            throw new AccesoDenegadoException("Identidad de usuario requerida");
        }
        politicaAcceso.validarPuedeCrear(usuario);

        // 0. Correo del remitente (D7c): el personal lo informa; el CLIENTE usa el de su token
        String remitenteEmail;
        if (politicaAcceso.puedeGestionar(usuario)) {
            remitenteEmail = NormalizadorCorreo.normalizar(request.remitenteEmail());
        } else {
            remitenteEmail = NormalizadorCorreo.normalizarOpcional(usuario.email());
        }
        String destinatarioEmail = NormalizadorCorreo.normalizarSiInformado(request.destinatarioEmail());

        // 1. Validar la comuna de destino antes de llamar al catalogo
        Comuna comunaDestino = comunaRepository.findById(request.destino().idComuna())
                .orElseThrow(() -> new ComunaNoEncontradaException(request.destino().idComuna()));

        // 1.1 Cotizacion del catalogo: valida servicio, sucursal activa y cobertura, y entrega la direccion de la sucursal
        Medidas medidasDeclaradas = Medidas.de(request.largoCm(), request.anchoCm(), request.altoCm());
        CotizacionCatalogoResponse cotizacion = catalogoClient.cotizar(new CotizacionCatalogoRequest(
                request.servicioId(),
                request.sucursalOrigenId(),
                comunaDestino.getIdComuna(),
                request.pesoKg(),
                medidasDeclaradas,
                true));

        // 1.2 El origen se copia de la sucursal (D2); una comuna desconocida es una inconsistencia entre catalogos
        CotizacionCatalogoResponse.DireccionSucursal sucursal = cotizacion.direccionSucursal();
        if (sucursal == null || sucursal.idComuna() == null) {
            throw new IllegalStateException("El catalogo no devolvio la direccion de la sucursal " + request.sucursalOrigenId());
        }
        Comuna comunaOrigen = comunaRepository.findById(sucursal.idComuna())
                .orElseThrow(() -> new IllegalStateException(
                        "La comuna " + sucursal.idComuna() + " de la sucursal " + request.sucursalOrigenId()
                                + " no existe en el catalogo geografico de envios"));

        // 2. Normalizar campos textuales (NFC, espacios, caracteres seguros, numero S/N)
        String calleOrigen = normalizadorDireccion.normalizarTexto(sucursal.calle(), "calleOrigen", true, 120);
        String numeroOrigen = normalizadorDireccion.normalizarNumero(sucursal.numero(), "numeroOrigen");
        String complementoOrigen = normalizadorDireccion.normalizarTexto(sucursal.complemento(), "complementoOrigen", false, 80);

        String calleDestino = normalizadorDireccion.normalizarTexto(request.destino().calle(), "calleDestino", true, 120);
        String numeroDestino = normalizadorDireccion.normalizarNumero(request.destino().numero(), "numeroDestino");
        String complementoDestino = normalizadorDireccion.normalizarTexto(request.destino().complemento(), "complementoDestino", false, 80);

        // 3. Generar codigo de seguimiento institucional unico (ignora cualquier valor enviado por el cliente)
        String codigoSeguimiento = generarCodigoUnicoConReintentos();

        // 4. Construir direcciones compuestas legadas para eventos y vistas
        String dirOrigenCompuesta = NormalizadorDireccion.componer(
                calleOrigen, numeroOrigen, complementoOrigen,
                comunaOrigen.getNombre(), comunaOrigen.getRegion().getNombre()
        );
        String dirDestinoCompuesta = NormalizadorDireccion.componer(
                calleDestino, numeroDestino, complementoDestino,
                comunaDestino.getNombre(), comunaDestino.getRegion().getNombre()
        );

        // 5. Persistir entidad con estructura normalizada 3FN y propietario
        Envio envio = new Envio(
                codigoSeguimiento,
                NormalizadorRut.normalizar(request.rutRemitente()),
                NormalizadorRut.normalizar(request.rutDestinatario()),
                calleOrigen,
                numeroOrigen,
                complementoOrigen,
                comunaOrigen,
                calleDestino,
                numeroDestino,
                complementoDestino,
                comunaDestino,
                request.pesoKg(),
                EstadoEnvio.CREADO
        );

        envio.setCreadoPorOid(usuario.oid());
        envio.setCreadoPorEmail(usuario.email());
        envio.setSucursalOrigenId(request.sucursalOrigenId());
        envio.setServicioId(request.servicioId());
        envio.setMedidasDeclaradas(medidasDeclaradas);
        envio.setPrecioEstimado(InstantaneaPrecio.desde(cotizacion));
        envio.setRemitenteEmail(remitenteEmail);
        envio.setDestinatarioEmail(destinatarioEmail);

        Envio envioGuardado = envioRepository.save(envio);

        String usuarioEmail = usuario.email();
        String usuarioRol = (usuario.roles() != null && !usuario.roles().isEmpty())
                ? String.join(",", usuario.roles()) : null;

        Map<String, Object> detallesCreacion = new LinkedHashMap<>();
        detallesCreacion.put("servicioId", request.servicioId());
        detallesCreacion.put("sucursalOrigenId", request.sucursalOrigenId());
        detallesCreacion.put("precioEstimadoClp", cotizacion.totalClp());
        detallesCreacion.put("zonaEstimada", cotizacion.zona());

        // 6. Publicacion de eventos post-commit para garantizar consistencia transaccional con usuario real
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    publicarEventoKafka(envioGuardado, null, EstadoEnvio.CREADO, usuarioEmail, usuarioRol, dirOrigenCompuesta, dirDestinoCompuesta, detallesCreacion);
                }
            });
        } else {
            publicarEventoKafka(envioGuardado, null, EstadoEnvio.CREADO, usuarioEmail, usuarioRol, dirOrigenCompuesta, dirDestinoCompuesta, detallesCreacion);
        }

        return EnvioResponse.fromEntity(envioGuardado, dirOrigenCompuesta, dirDestinoCompuesta);
    }

    public EnvioResponse obtenerPorId(Long id, UsuarioActual usuario) {
        if (usuario == null) {
            throw new AccesoDenegadoException("Identidad de usuario requerida");
        }
        politicaAcceso.validarPuedeListar(usuario);

        Envio envio = buscarPorId(id);

        String correoNormalizado = NormalizadorCorreo.normalizarOpcional(usuario.email());
        if (!politicaAcceso.puedeVerEnvio(usuario, envio, correoNormalizado)) {
            throw new AccesoDenegadoException("No tiene acceso a este envío");
        }

        String dirOrigen = obtenerDireccionOrigenCompuesta(envio);
        String dirDestino = obtenerDireccionDestinoCompuesta(envio);
        return EnvioResponse.fromEntity(envio, dirOrigen, dirDestino);
    }

    public SeguimientoPublicoResponse obtenerSeguimientoPublico(String codigoSeguimiento) {
        Envio envio = envioRepository.findByCodigoSeguimiento(codigoSeguimiento)
                .orElseThrow(() -> new EnvioNoEncontradoException(codigoSeguimiento));

        String ciudadOrigen = (envio.getComunaOrigen() != null)
                ? envio.getComunaOrigen().getNombre() + ", " + envio.getComunaOrigen().getRegion().getNombre()
                : "No especificada";

        String ciudadDestino = (envio.getComunaDestino() != null)
                ? envio.getComunaDestino().getNombre() + ", " + envio.getComunaDestino().getRegion().getNombre()
                : "No especificada";

        Optional<ServicioCatalogoResumen> servicio = (envio.getServicioId() != null)
                ? consultaCatalogoPublico.servicio(envio.getServicioId())
                : Optional.empty();

        SucursalOrigenPublica sucursalOrigen = (envio.getSucursalOrigenId() != null)
                ? consultaCatalogoPublico.sucursal(envio.getSucursalOrigenId()).map(this::aSucursalPublica).orElse(null)
                : null;

        LocalDateTime fechaEstimada = ReglasSeguimientoPublico.calcularFechaEstimada(
                envio.getEstado(),
                envio.getFechaAceptacion(),
                servicio.map(ServicioCatalogoResumen::plazoMaxDias).orElse(null)
        );

        String servicioContratado = servicio.map(ServicioCatalogoResumen::nombre).orElse(null);
        String courierAsignado = null;

        List<EventoSeguimientoDto> historial = ReglasSeguimientoPublico.construirHistorial(
                envio.getEstado(),
                envio.getFechaCreacion(),
                envio.getFechaAceptacion(),
                envio.getFechaActualizacion()
        );

        return new SeguimientoPublicoResponse(
                envio.getCodigoSeguimiento(),
                envio.getEstado(),
                ciudadOrigen,
                ciudadDestino,
                fechaEstimada,
                servicioContratado,
                courierAsignado,
                envio.getPesoKg(),
                envio.getFechaCreacion(),
                envio.getFechaActualizacion(),
                historial,
                sucursalOrigen
        );
    }

    private SucursalOrigenPublica aSucursalPublica(SucursalCatalogoResumen sucursal) {
        String direccion = null;
        String calle = sucursal.calle();
        String numero = sucursal.numero();
        if (calle != null && !calle.isBlank() && numero != null && !numero.isBlank()) {
            direccion = calle.trim() + " " + numero.trim();
        } else if (calle != null && !calle.isBlank()) {
            direccion = calle.trim();
        } else if (numero != null && !numero.isBlank()) {
            direccion = numero.trim();
        }

        String comuna = null;
        if (sucursal.idComuna() != null) {
            comuna = comunaRepository.findById(sucursal.idComuna())
                    .map(c -> c.getNombre() + ", " + (c.getRegion() != null ? c.getRegion().getNombre() : ""))
                    .orElse(null);
        }

        return new SucursalOrigenPublica(sucursal.nombre(), direccion, comuna);
    }

    public List<EnvioResponse> listar(
            EstadoEnvio estado,
            LocalDateTime fechaDesde,
            LocalDateTime fechaHasta,
            UsuarioActual usuario) {

        if (usuario == null) {
            throw new AccesoDenegadoException("Identidad de usuario requerida");
        }
        politicaAcceso.validarPuedeListar(usuario);

        Specification<Envio> specification = Specification.where(null);

        if (estado != null) {
            specification = specification.and(
                    (root, query, cb) ->
                            cb.equal(root.get("estado"), estado)
            );
        }

        if (fechaDesde != null) {
            specification = specification.and(
                    (root, query, cb) ->
                            cb.greaterThanOrEqualTo(
                                    root.get("fechaCreacion"),
                                    fechaDesde
                            )
            );
        }

        if (fechaHasta != null) {
            specification = specification.and(
                    (root, query, cb) ->
                            cb.lessThanOrEqualTo(
                                    root.get("fechaCreacion"),
                                    fechaHasta
                            )
            );
        }

        // Filtro por propietario a nivel de consulta SQL (D1, D3, D5)
        // El CLIENTE ve los envios que creo (oid) o cuyo remitente coincide con su correo normalizado (D8)
        if (!politicaAcceso.puedeVerTodos(usuario)) {
            final String correoNormalizado = NormalizadorCorreo.normalizarOpcional(usuario.email());
            specification = specification.and(
                    (root, query, cb) -> correoNormalizado == null
                            ? cb.equal(root.get("creadoPorOid"), usuario.oid())
                            : cb.or(
                                    cb.equal(root.get("creadoPorOid"), usuario.oid()),
                                    cb.equal(root.get("remitenteEmail"), correoNormalizado))
            );
        }

        return envioRepository.findAll(specification)
                .stream()
                .map(e -> EnvioResponse.fromEntity(
                        e,
                        obtenerDireccionOrigenCompuesta(e),
                        obtenerDireccionDestinoCompuesta(e)
                ))
                .toList();
    }

    @Transactional
    public EnvioResponse actualizarEstado(Long id, EstadoEnvio nuevoEstado, UsuarioActual usuario) {

        if (usuario == null) {
            throw new AccesoDenegadoException("Identidad de usuario requerida");
        }
        politicaAcceso.validarPuedeGestionar(usuario);

        // La aceptacion tiene su propio endpoint: recalcula el precio y descuenta el cupo del servicio del envio
        if (nuevoEstado == EstadoEnvio.ACEPTADO) {
            throw new AceptacionRequiereEndpointException();
        }
        if (nuevoEstado == EstadoEnvio.CANCELADO) {
            throw new CancelacionRequiereEndpointException();
        }

        String usuarioEmail = usuario.email();
        String usuarioRol = (usuario.roles() != null && !usuario.roles().isEmpty())
                ? String.join(",", usuario.roles()) : null;

        return actualizarEstadoInterno(id, nuevoEstado, usuarioEmail, usuarioRol);
    }

    private EnvioResponse actualizarEstadoInterno(
            Long id,
            EstadoEnvio nuevoEstado,
            String usuarioEmail,
            String usuarioRol) {

        Envio envio = bloquearParaActualizar(id);

        validarTransicion(envio.getEstado(), nuevoEstado);

        // D9c: un envio con servicio no avanza a bodega o ruta sin precio final (los envios antiguos sin servicio si)
        if ((nuevoEstado == EstadoEnvio.EN_BODEGA || nuevoEstado == EstadoEnvio.EN_RUTA)
                && envio.getServicioId() != null
                && (envio.getPrecioFinal() == null || envio.getPrecioFinal().totalClp() == null)) {
            throw new EnvioSinPrecioFinalException(id);
        }

        EstadoEnvio estadoAnterior = envio.getEstado();

        envio.setEstado(nuevoEstado);

        Envio envioGuardado = envioRepository.save(envio);

        String dirOrigen = obtenerDireccionOrigenCompuesta(envioGuardado);
        String dirDestino = obtenerDireccionDestinoCompuesta(envioGuardado);

        // Publicacion post-commit
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    publicarEventosRabbitMQ(envioGuardado, nuevoEstado, dirOrigen, dirDestino, null);
                    publicarEventoKafka(envioGuardado, estadoAnterior, nuevoEstado, usuarioEmail, usuarioRol, dirOrigen, dirDestino, null);
                }
            });
        } else {
            publicarEventosRabbitMQ(envioGuardado, nuevoEstado, dirOrigen, dirDestino, null);
            publicarEventoKafka(envioGuardado, estadoAnterior, nuevoEstado, usuarioEmail, usuarioRol, dirOrigen, dirDestino, null);
        }

        return EnvioResponse.fromEntity(envioGuardado, dirOrigen, dirDestino);
    }

    /**
     * Aceptacion con verificacion (D5): bloquea el envio, recalcula el precio con el peso y las medidas
     * verificados, descuenta el cupo del servicio del envio y registra la compensacion por si la
     * transaccion se revierte.
     */
    @Transactional
    public EnvioResponse aceptar(Long id, AceptarEnvioRequest solicitud, UsuarioActual usuario) {
        if (usuario == null) {
            throw new AccesoDenegadoException("Identidad de usuario requerida");
        }
        politicaAcceso.validarPuedeGestionar(usuario);
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("La aceptacion requiere una transaccion activa");
        }

        Envio envio = bloquearParaActualizar(id);
        validarTransicion(envio.getEstado(), EstadoEnvio.ACEPTADO);
        if (envio.getServicioId() == null || envio.getSucursalOrigenId() == null) {
            throw new EnvioSinServicioException(id);
        }

        // D12: sin medidas en la aceptacion se usan las declaradas
        Medidas verificadas = Medidas.de(solicitud.largoCm(), solicitud.anchoCm(), solicitud.altoCm());
        if (verificadas == null) {
            verificadas = envio.getMedidasDeclaradas();
        }

        // La sucursal puede haberse desactivado despues del pre-registro: el paquete ya esta en ella
        CotizacionCatalogoResponse cotizacion = catalogoClient.cotizar(new CotizacionCatalogoRequest(
                envio.getServicioId(),
                envio.getSucursalOrigenId(),
                envio.getComunaDestino().getIdComuna(),
                solicitud.pesoVerificadoKg(),
                verificadas,
                false));

        Long servicioId = envio.getServicioId();
        try {
            catalogoClient.descontarCapacidad(servicioId);
        } catch (CatalogoNoDisponibleException e) {
            // D6c: el resultado del descuento es incierto, no se compensa; queda para conciliacion manual
            log.error("Resultado incierto al descontar el cupo del servicio {} del envio {}: no se compensa, requiere conciliacion manual",
                    servicioId, id, e);
            throw e;
        }
        registrarCompensacion(servicioId, id);

        EstadoEnvio estadoAnterior = envio.getEstado();
        InstantaneaPrecio precioFinal = InstantaneaPrecio.desde(cotizacion);
        envio.registrarAceptacion(
                solicitud.pesoVerificadoKg(),
                verificadas,
                precioFinal,
                NormalizadorCorreo.normalizarOpcional(usuario.email()),
                LocalDateTime.now());

        TicketPicking ticket = (ticketPickingRepository != null)
                ? ticketPickingRepository.save(TicketPicking.pendiente(envio, resolverZona(envio), LocalDateTime.now()))
                : null;

        Envio guardado = envioRepository.saveAndFlush(envio);

        String dirOrigen = obtenerDireccionOrigenCompuesta(guardado);
        String dirDestino = obtenerDireccionDestinoCompuesta(guardado);
        String usuarioEmail = usuario.email();
        String usuarioRol = (usuario.roles() != null && !usuario.roles().isEmpty())
                ? String.join(",", usuario.roles()) : null;
        Map<String, Object> detalles = detallesAceptacion(guardado, solicitud.observacion());

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                publicarEventosRabbitMQ(guardado, EstadoEnvio.ACEPTADO, dirOrigen, dirDestino, ticket);
                publicarEventoKafka(guardado, estadoAnterior, EstadoEnvio.ACEPTADO, usuarioEmail, usuarioRol, dirOrigen, dirDestino, detalles);
            }
        });

        return EnvioResponse.fromEntity(guardado, dirOrigen, dirDestino);
    }

    private Envio bloquearParaActualizar(Long id) {
        try {
            return envioRepository.findByIdParaActualizar(id)
                    .orElseThrow(() -> new EnvioNoEncontradoException(id));
        } catch (PessimisticLockingFailureException e) {
            throw new EnvioBloqueadoException(id);
        }
    }

    private void registrarCompensacion(Long servicioId, Long envioId) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_COMMITTED) {
                    return;
                }
                try {
                    catalogoClient.devolverCapacidad(servicioId);
                    log.warn("Cupo devuelto al servicio {} tras revertir la aceptacion del envio {}", servicioId, envioId);
                } catch (RuntimeException e) {
                    log.error("Compensacion fallida: no se devolvio el cupo del servicio {} del envio {}", servicioId, envioId, e);
                }
            }
        });
    }

    private Map<String, Object> detallesAceptacion(Envio envio, String observacion) {
        Medidas declaradas = envio.getMedidasDeclaradas();
        Medidas verificadas = envio.getMedidasVerificadas();
        boolean corregido = envio.getPesoKg() == null
                || envio.getPesoVerificadoKg() == null
                || envio.getPesoKg().compareTo(envio.getPesoVerificadoKg()) != 0
                || !Objects.equals(declaradas, verificadas);

        Map<String, Object> detalles = new LinkedHashMap<>();
        detalles.put("pesoDeclaradoKg", envio.getPesoKg());
        detalles.put("pesoVerificadoKg", envio.getPesoVerificadoKg());
        detalles.put("medidasDeclaradas", medidasComoMapa(declaradas));
        detalles.put("medidasVerificadas", medidasComoMapa(verificadas));
        detalles.put("precioEstimadoClp", envio.getPrecioEstimado() != null ? envio.getPrecioEstimado().totalClp() : null);
        detalles.put("precioFinalClp", envio.getPrecioFinal() != null ? envio.getPrecioFinal().totalClp() : null);
        detalles.put("zona", envio.getPrecioFinal() != null ? envio.getPrecioFinal().zona() : null);
        detalles.put("servicioId", envio.getServicioId());
        detalles.put("corregido", corregido);
        String obs = observacion != null ? observacion.strip() : null;
        detalles.put("observacion", (obs == null || obs.isEmpty()) ? null : obs);
        return detalles;
    }

    private Map<String, Object> medidasComoMapa(Medidas medidas) {
        if (medidas == null) {
            return null;
        }
        Map<String, Object> mapa = new LinkedHashMap<>();
        mapa.put("largoCm", medidas.largoCm());
        mapa.put("anchoCm", medidas.anchoCm());
        mapa.put("altoCm", medidas.altoCm());
        return mapa;
    }

    @Transactional
    public void solicitarGeneracionEtiqueta(Long id, UsuarioActual usuario) {
        if (usuario == null) {
            throw new AccesoDenegadoException("Identidad de usuario requerida");
        }
        politicaAcceso.validarPuedeSolicitarEtiqueta(usuario);

        Envio envio = buscarPorId(id);
        String correlationId = envio.getCodigoSeguimiento();
        String dirOrigen = obtenerDireccionOrigenCompuesta(envio);
        String dirDestino = obtenerDireccionDestinoCompuesta(envio);

        EtiquetaPayload payloadEtiqueta = new EtiquetaPayload(
                envio.getId(),
                envio.getCodigoSeguimiento(),
                envio.getRutRemitente(),
                envio.getRutDestinatario(),
                dirOrigen,
                dirDestino,
                envio.getPesoKg(),
                "PDF_TERMICO_10X15",
                LocalDateTime.now(),
                envio.getCalleOrigen(),
                envio.getNumeroOrigen(),
                envio.getComplementoOrigen(),
                envio.getComunaOrigen() != null ? envio.getComunaOrigen().getNombre() : null,
                (envio.getComunaOrigen() != null && envio.getComunaOrigen().getRegion() != null) ? envio.getComunaOrigen().getRegion().getNombre() : null,
                envio.getCalleDestino(),
                envio.getNumeroDestino(),
                envio.getComplementoDestino(),
                envio.getComunaDestino() != null ? envio.getComunaDestino().getNombre() : null,
                (envio.getComunaDestino() != null && envio.getComunaDestino().getRegion() != null) ? envio.getComunaDestino().getRegion().getNombre() : null
        );

        MensajeEnvelope<EtiquetaPayload> mensajeEtiqueta = MensajeEnvelope.de(
                "ETIQUETA_ROTULADO_GENERAR",
                correlationId,
                payloadEtiqueta
        );
        publicadorRabbitMQ.publicar(
                RabbitMQConfig.EXCHANGE_DIRECT,
                RabbitMQConfig.ROUTING_KEY_LABEL,
                mensajeEtiqueta
        );
    }

    public List<RegionConComunasResponse> listarCatalogoGeografico() {
        List<Region> regiones = regionRepository.findAllByOrderByIdRegionAsc();
        return regiones.stream()
                .map(r -> new RegionConComunasResponse(
                        r.getIdRegion(),
                        r.getNombre(),
                        r.getComunas().stream()
                                .map(c -> new RegionConComunasResponse.ComunaItemResponse(
                                         c.getIdComuna(),
                                         c.getNombre()
                                ))
                                .toList()
                ))
                .toList();
    }

    private String generarCodigoUnicoConReintentos() {
        for (int intento = 0; intento < MAX_INTENTOS_CODIGO; intento++) {
            String codigo = generadorCodigoSeguimiento.generar();
            if (!envioRepository.existsByCodigoSeguimiento(codigo)) {
                return codigo;
            }
        }
        throw new IllegalStateException("No fue posible generar un código de seguimiento único tras " + MAX_INTENTOS_CODIGO + " reintentos");
    }

    private String obtenerDireccionOrigenCompuesta(Envio envio) {
        String comuna = (envio.getComunaOrigen() != null) ? envio.getComunaOrigen().getNombre() : "";
        String region = (envio.getComunaOrigen() != null && envio.getComunaOrigen().getRegion() != null)
                ? envio.getComunaOrigen().getRegion().getNombre() : "";
        return NormalizadorDireccion.componer(
                envio.getCalleOrigen(),
                envio.getNumeroOrigen(),
                envio.getComplementoOrigen(),
                comuna,
                region
        );
    }

    private String obtenerDireccionDestinoCompuesta(Envio envio) {
        String comuna = (envio.getComunaDestino() != null) ? envio.getComunaDestino().getNombre() : "";
        String region = (envio.getComunaDestino() != null && envio.getComunaDestino().getRegion() != null)
                ? envio.getComunaDestino().getRegion().getNombre() : "";
        return NormalizadorDireccion.componer(
                envio.getCalleDestino(),
                envio.getNumeroDestino(),
                envio.getComplementoDestino(),
                comuna,
                region
        );
    }

    private void publicarEventoKafka(
            Envio envio,
            EstadoEnvio estadoAnterior,
            EstadoEnvio estadoNuevo,
            String usuarioEmail,
            String usuarioRol,
            String dirOrigen,
            String dirDestino,
            Map<String, Object> detalles) {
        EventoEnvioKafka evento = EventoEnvioKafka.deTransicion(
                envio,
                estadoAnterior,
                estadoNuevo,
                usuarioEmail,
                usuarioRol,
                dirOrigen,
                dirDestino,
                detalles
        );
        publicadorKafkaEnvios.publicarEvento(evento);
    }

    private void publicarEventosRabbitMQ(Envio envio, EstadoEnvio nuevoEstado, String dirOrigen, String dirDestino, TicketPicking ticket) {
        String correlationId = envio.getCodigoSeguimiento();

        String comDestino = (envio.getComunaDestino() != null) ? envio.getComunaDestino().getNombre() : null;
        String regDestino = (envio.getComunaDestino() != null && envio.getComunaDestino().getRegion() != null) ? envio.getComunaDestino().getRegion().getNombre() : null;
        String comOrigen = (envio.getComunaOrigen() != null) ? envio.getComunaOrigen().getNombre() : null;
        String regOrigen = (envio.getComunaOrigen() != null && envio.getComunaOrigen().getRegion() != null) ? envio.getComunaOrigen().getRegion().getNombre() : null;

        if (nuevoEstado == EstadoEnvio.ACEPTADO) {
            // 1. Mensaje de notificacion por email
            publicarCorreo(envio, nuevoEstado, "EMAIL_ENVIO_ACEPTADO",
                    "Envio Aceptado - " + envio.getCodigoSeguimiento(),
                    "Su envio ha sido aceptado y se encuentra en preparacion.", correlationId);

            // 2. Mensaje para ticket de picking en bodega con datos estructurados
            publicarTicketBodega(envio, ticket);
        } else if (nuevoEstado == EstadoEnvio.EN_BODEGA) {
            EtiquetaPayload payloadEtiqueta = new EtiquetaPayload(
                    envio.getId(),
                    envio.getCodigoSeguimiento(),
                    envio.getRutRemitente(),
                    envio.getRutDestinatario(),
                    dirOrigen,
                    dirDestino,
                    envio.getPesoKg(),
                    "PDF_TERMICO_10X15",
                    LocalDateTime.now(),
                    envio.getCalleOrigen(),
                    envio.getNumeroOrigen(),
                    envio.getComplementoOrigen(),
                    comOrigen,
                    regOrigen,
                    envio.getCalleDestino(),
                    envio.getNumeroDestino(),
                    envio.getComplementoDestino(),
                    comDestino,
                    regDestino
            );
            MensajeEnvelope<EtiquetaPayload> mensajeEtiqueta = MensajeEnvelope.de(
                    "ETIQUETA_ROTULADO_GENERAR",
                    correlationId,
                    payloadEtiqueta
            );
            publicadorRabbitMQ.publicar(
                    RabbitMQConfig.EXCHANGE_DIRECT,
                    RabbitMQConfig.ROUTING_KEY_LABEL,
                    mensajeEtiqueta
            );
        } else if (nuevoEstado == EstadoEnvio.EN_RUTA) {
            publicarCorreo(envio, nuevoEstado, "EMAIL_ENVIO_EN_RUTA",
                    "Envio en Ruta - " + envio.getCodigoSeguimiento(),
                    "Su envio se encuentra en ruta hacia la direccion de destino.", correlationId);
        } else if (nuevoEstado == EstadoEnvio.ENTREGADO) {
            publicarCorreo(envio, nuevoEstado, "EMAIL_ENVIO_ENTREGADO",
                    "Envio Entregado - " + envio.getCodigoSeguimiento(),
                    "Su envio ha sido entregado exitosamente en la direccion de destino.", correlationId);
        }
    }

    private void publicarCorreo(Envio envio, EstadoEnvio estado, String tipo, String asunto, String mensaje, String correlationId) {
        if (envio.getRemitenteEmail() == null && envio.getDestinatarioEmail() == null) {
            log.info("Envio sin correos registrados; no se publica notificacion: codigo={}, estado={}",
                    envio.getCodigoSeguimiento(), estado);
            return;
        }
        NotificacionEmailPayload payload = new NotificacionEmailPayload(
                envio.getId(), envio.getCodigoSeguimiento(), envio.getRutRemitente(), envio.getRutDestinatario(),
                estado, asunto, mensaje, LocalDateTime.now(), envio.getRemitenteEmail(), envio.getDestinatarioEmail());
        publicadorRabbitMQ.publicar(RabbitMQConfig.EXCHANGE_DIRECT, RabbitMQConfig.ROUTING_KEY_EMAIL,
                MensajeEnvelope.de(tipo, correlationId, payload));
    }

    private Envio buscarPorId(Long id) {
        return envioRepository.findById(id)
                .orElseThrow(() -> new EnvioNoEncontradoException(id));
    }

    private void validarTransicion(
            EstadoEnvio estadoActual,
            EstadoEnvio nuevoEstado) {

        boolean valida =
                (estadoActual == EstadoEnvio.CREADO
                        && (nuevoEstado == EstadoEnvio.ACEPTADO
                        || nuevoEstado == EstadoEnvio.CANCELADO))
                ||
                (estadoActual == EstadoEnvio.ACEPTADO
                        && (nuevoEstado == EstadoEnvio.EN_BODEGA
                        || nuevoEstado == EstadoEnvio.CANCELADO))
                ||
                (estadoActual == EstadoEnvio.EN_BODEGA
                        && (nuevoEstado == EstadoEnvio.EN_RUTA
                        || nuevoEstado == EstadoEnvio.CANCELADO))
                ||
                (estadoActual == EstadoEnvio.EN_RUTA
                        && nuevoEstado == EstadoEnvio.ENTREGADO);

        if (!valida) {
            throw new TransicionEstadoInvalidaException(
                    estadoActual,
                    nuevoEstado
            );
        }
    }

    public void publicarTicketBodega(Envio envio, TicketPicking ticket) {
        String dirOrigen = obtenerDireccionOrigenCompuesta(envio);
        String dirDestino = obtenerDireccionDestinoCompuesta(envio);
        String comDestino = (envio.getComunaDestino() != null) ? envio.getComunaDestino().getNombre() : null;
        String regDestino = (envio.getComunaDestino() != null && envio.getComunaDestino().getRegion() != null) ? envio.getComunaDestino().getRegion().getNombre() : null;
        String comOrigen = (envio.getComunaOrigen() != null) ? envio.getComunaOrigen().getNombre() : null;
        String regOrigen = (envio.getComunaOrigen() != null && envio.getComunaOrigen().getRegion() != null) ? envio.getComunaOrigen().getRegion().getNombre() : null;
        String correlationId = envio.getCodigoSeguimiento();

        Long ticketId = (ticket != null) ? ticket.getId() : null;
        String zonaPicking = (ticket != null && ticket.getZonaPicking() != null) ? ticket.getZonaPicking().codigo() : null;

        TicketBodegaPayload payloadBodega = new TicketBodegaPayload(
                envio.getId(),
                envio.getCodigoSeguimiento(),
                envio.getRutRemitente(),
                envio.getRutDestinatario(),
                dirOrigen,
                dirDestino,
                envio.getPesoKg(),
                LocalDateTime.now(),
                "Generar ticket de picking y rotulado para recepcion en bodega",
                envio.getCalleOrigen(),
                envio.getNumeroOrigen(),
                envio.getComplementoOrigen(),
                comOrigen,
                regOrigen,
                envio.getCalleDestino(),
                envio.getNumeroDestino(),
                envio.getComplementoDestino(),
                comDestino,
                regDestino,
                ticketId,
                zonaPicking
        );
        MensajeEnvelope<TicketBodegaPayload> mensajeBodega = MensajeEnvelope.de(
                "TICKET_BODEGA_GENERAR",
                correlationId,
                payloadBodega
        );
        publicadorRabbitMQ.publicar(
                RabbitMQConfig.EXCHANGE_DIRECT,
                RabbitMQConfig.ROUTING_KEY_WAREHOUSE,
                mensajeBodega
        );
    }

    public ZonaPicking resolverZona(Envio envio) {
        if (envio.getComunaDestino() == null || envio.getComunaDestino().getRegion() == null || zonaPickingRegionRepository == null) {
            log.warn("Envio {} sin comuna o region de destino, usando ZONA_GENERAL", envio.getId());
            return ZonaPicking.ZONA_GENERAL;
        }
        Integer idRegion = envio.getComunaDestino().getRegion().getIdRegion();
        return zonaPickingRegionRepository.findById(idRegion)
                .map(ZonaPickingRegion::getZonaPicking)
                .orElseGet(() -> {
                    log.warn("Region {} sin zona de picking asignada, usando ZONA_GENERAL", idRegion);
                    return ZonaPicking.ZONA_GENERAL;
                });
    }

    private static final Set<EstadoEnvio> ESTADOS_CANCELABLES =
            EnumSet.of(EstadoEnvio.CREADO, EstadoEnvio.ACEPTADO, EstadoEnvio.EN_BODEGA);
    private static final Set<EstadoEnvio> ESTADOS_CON_CUPO =
            EnumSet.of(EstadoEnvio.ACEPTADO, EstadoEnvio.EN_BODEGA);

    @Transactional
    public EnvioResponse cancelar(Long id, CancelarEnvioRequest solicitud, UsuarioActual usuario) {
        if (usuario == null) {
            throw new AccesoDenegadoException("Identidad de usuario requerida");
        }
        politicaAcceso.validarPuedeGestionar(usuario);
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("La cancelacion requiere una transaccion activa");
        }

        Envio envio = bloquearParaActualizar(id);
        EstadoEnvio estadoAnterior = envio.getEstado();
        if (!ESTADOS_CANCELABLES.contains(estadoAnterior)) {
            throw new EnvioNoCancelableException(id, estadoAnterior);
        }

        MotivoCancelacion motivo = MotivoCancelacion.desde(solicitud.motivo())
                .orElseThrow(() -> new ParametroInvalidoException("El motivo de cancelacion no es valido"));
        String detalle = solicitud.detalleNormalizado();
        envio.registrarCancelacion(motivo, detalle,
                NormalizadorCorreo.normalizarOpcional(usuario.email()), LocalDateTime.now());
        Envio guardado = envioRepository.saveAndFlush(envio);

        Long servicioId = guardado.getServicioId();
        boolean requiereDevolucion = ESTADOS_CON_CUPO.contains(estadoAnterior) && servicioId != null;
        String dirOrigen = obtenerDireccionOrigenCompuesta(guardado);
        String dirDestino = obtenerDireccionDestinoCompuesta(guardado);
        String usuarioEmail = usuario.email();
        String usuarioRol = (usuario.roles() != null && !usuario.roles().isEmpty())
                ? String.join(",", usuario.roles()) : null;

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                Boolean cupoDevuelto = requiereDevolucion ? devolverCupo(servicioId, id) : null;
                Map<String, Object> detalles = new LinkedHashMap<>();
                detalles.put("motivo", motivo.name());
                detalles.put("detalle", detalle);
                detalles.put("servicioId", servicioId);
                detalles.put("cupoDevuelto", cupoDevuelto);
                publicarEventoKafka(guardado, estadoAnterior, EstadoEnvio.CANCELADO,
                        usuarioEmail, usuarioRol, dirOrigen, dirDestino, detalles);
            }
        });

        return EnvioResponse.fromEntity(guardado, dirOrigen, dirDestino);
    }

    private boolean devolverCupo(Long servicioId, Long envioId) {
        try {
            catalogoClient.devolverCapacidad(servicioId);
            return true;
        } catch (RuntimeException e) {
            log.error("No se devolvio el cupo del servicio {} al cancelar el envio {}: requiere conciliacion manual",
                    servicioId, envioId, e);
            return false;
        }
    }

}
