import java.io.File;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

public class Servidor {
    private ServerSocket servidor;
    private final ExecutorService pool;
    private final List<AtenderCliente> clientes;
    private final List<SalaJuego> salas;
    private final Map<String, DatosUsuario> usuarios;
    private final Set<String> usuariosActivos;
    private final List<Reto> retos;

    private static final String FICHERO_USUARIOS = "usuarios.xml";
    private static final String FICHERO_USUARIOS_DTD = "usuarios.dtd";
    private static final String FICHERO_RETOS = "retos.xml";

    private static class DatosUsuario {
        final String contrasena;
        int victorias;

        DatosUsuario(String contrasena, int victorias) {
            this.contrasena = contrasena;
            this.victorias = victorias;
        }
    }

    public Servidor(int puerto) {
        this.pool = Executors.newCachedThreadPool();
        this.clientes = Collections.synchronizedList(new ArrayList<>());
        this.salas = Collections.synchronizedList(new ArrayList<>());
        this.usuarios = Collections.synchronizedMap(new HashMap<>());
        this.usuariosActivos = Collections.synchronizedSet(new HashSet<>());
        this.retos = Collections.synchronizedList(new ArrayList<>());

        this.cargarUsuariosXML();
        this.cargarRetosXML();

        try {
            this.servidor = new ServerSocket(puerto);
            System.out.println("✅ Servidor Cifras Exprés iniciado en el puerto " + puerto);
        } catch (IOException e) {
            System.err.println("❌ Error: No se pudo iniciar el servidor en el puerto " + puerto);
            System.exit(1);
        }
    }

    public void ejecutarTarea(Runnable tarea) {
        this.pool.execute(tarea);
    }

    private void guardarUsuariosXML() {
        try {
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            DocumentBuilder db = dbf.newDocumentBuilder();
            Document doc = db.newDocument();

            Element raiz = doc.createElement("usuarios");
            doc.appendChild(raiz);

            synchronized (this.usuarios) {
                for (Map.Entry<String, DatosUsuario> entrada : this.usuarios.entrySet()) {
                    Element elemUsuario = doc.createElement("usuario");
                    elemUsuario.setAttribute("nombre", entrada.getKey());

                    Element elemPass = doc.createElement("password");
                    elemPass.setTextContent(entrada.getValue().contrasena);
                    elemUsuario.appendChild(elemPass);

                    Element elemVictorias = doc.createElement("victorias");
                    elemVictorias.setTextContent(String.valueOf(entrada.getValue().victorias));
                    elemUsuario.appendChild(elemVictorias);

                    raiz.appendChild(elemUsuario);
                }
            }

            TransformerFactory transformerFactory = TransformerFactory.newInstance();
            Transformer transformer = transformerFactory.newTransformer();
            transformer.setOutputProperty(OutputKeys.DOCTYPE_SYSTEM, Servidor.FICHERO_USUARIOS_DTD);

            DOMSource origen = new DOMSource(doc);
            StreamResult destino = new StreamResult(new File(Servidor.FICHERO_USUARIOS));
            transformer.transform(origen, destino);

            System.out.println("💾 Usuarios guardados en XML correctamente.");
        } catch (Exception e) {
            System.out.println("Error al guardar XML de usuarios: " + e.getMessage());
        }
    }

    private void cargarUsuariosXML() {
        File fichero = new File(Servidor.FICHERO_USUARIOS);
        if (!fichero.exists()) {
            return;
        }

        try {
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            DocumentBuilder db = dbf.newDocumentBuilder();
            Document doc = db.parse(fichero);

            NodeList lista = doc.getElementsByTagName("usuario");
            for (int i = 0; i < lista.getLength(); i++) {
                Node nodo = lista.item(i);
                if (nodo.getNodeType() == Node.ELEMENT_NODE) {
                    Element elemento = (Element) nodo;
                    String nombreUsuario = elemento.getAttribute("nombre");

                    String contrasena = elemento.getElementsByTagName("password").item(0).getTextContent();
                    int victorias = Integer.parseInt(elemento.getElementsByTagName("victorias").item(0).getTextContent().trim());

                    this.usuarios.put(nombreUsuario, new DatosUsuario(contrasena, victorias));
                }
            }
            System.out.println("📂 Usuarios cargados desde XML: " + this.usuarios.size());
        } catch (Exception e) {
            System.out.println("Error al cargar XML de usuarios: " + e.getMessage());
        }
    }

    private void cargarRetosXML() {
        File fichero = new File(Servidor.FICHERO_RETOS);
        if (!fichero.exists()) {
            System.out.println("⚠️ No se encontró " + FICHERO_RETOS + ". Se generarán retos aleatorios.");
            return;
        }

        try {
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            DocumentBuilder db = dbf.newDocumentBuilder();
            Document doc = db.parse(fichero);

            NodeList listaRetos = doc.getElementsByTagName("reto");
            for (int i = 0; i < listaRetos.getLength(); i++) {
                Node nodo = listaRetos.item(i);
                if (nodo.getNodeType() == Node.ELEMENT_NODE) {
                    Element elemReto = (Element) nodo;
                    int objetivo = Integer.parseInt(elemReto.getElementsByTagName("objetivo").item(0).getTextContent().trim());

                    NodeList nodosNumeros = elemReto.getElementsByTagName("numero");
                    List<Integer> numeros = new ArrayList<>();
                    for (int j = 0; j < nodosNumeros.getLength(); j++) {
                        numeros.add(Integer.parseInt(nodosNumeros.item(j).getTextContent().trim()));
                    }
                    this.retos.add(new Reto(objetivo, numeros));
                }
            }
            System.out.println("📂 Retos cargados desde XML: " + this.retos.size());
        } catch (Exception e) {
            System.out.println("Error al cargar XML de retos: " + e.getMessage());
        }
    }

    public Reto obtenerRetoRonda(int indice) {
        synchronized (this.retos) {
            if (!this.retos.isEmpty()) {
                return this.retos.get(indice % this.retos.size());
            }
        }
        return Reto.generarAleatorio();
    }

    public void iniciar() {
        try {
            System.out.println("Esperando jugadores...");
            while (true) {
                Socket socket = this.servidor.accept();
                String ipLimpia = socket.getInetAddress().getHostAddress();
                int puerto = socket.getPort();
                System.out.println("🔗 Nueva conexión: " + ipLimpia + ":" + puerto);

                AtenderCliente cliente = new AtenderCliente(socket, this);
                this.clientes.add(cliente);
                this.pool.execute(cliente);
            }
        } catch (IOException e) {
            System.out.println("Error en el bucle principal del servidor: " + e.getMessage());
        } finally {
            this.pool.shutdown();
        }
    }

    public boolean registrarUsuario(String usuario, String contrasena) {
        synchronized (this.usuarios) {
            if (this.usuarios.containsKey(usuario)) {
                return false;
            }

            this.usuarios.put(usuario, new DatosUsuario(contrasena, 0));
            System.out.println("📝 Nuevo usuario registrado: " + usuario);
            this.guardarUsuariosXML();
            return true;
        }
    }

    public boolean autenticarUsuario(String nombreUsuario, String contrasena) {
        synchronized (this.usuarios) {
            DatosUsuario datos = this.usuarios.get(nombreUsuario);
            if (datos == null || !datos.contrasena.equals(contrasena)) {
                return false;
            }

            synchronized (this.usuariosActivos) {
                if (this.usuariosActivos.contains(nombreUsuario)) {
                    System.out.println("⚠️ Intento de doble login para: " + nombreUsuario);
                    return false;
                }
                this.usuariosActivos.add(nombreUsuario);
                return true;
            }
        }
    }

    public int obtenerVictoriasUsuario(String nombreUsuario) {
        synchronized (this.usuarios) {
            DatosUsuario datos = this.usuarios.get(nombreUsuario);
            return datos != null ? datos.victorias : 0;
        }
    }

    public void registrarVictoria(String nombreUsuario) {
        synchronized (this.usuarios) {
            DatosUsuario datos = this.usuarios.get(nombreUsuario);
            if (datos != null) {
                datos.victorias++;
                this.guardarUsuariosXML();
            }
        }
    }

    public void eliminarSesionUsuario(String nombreUsuario) {
        if (nombreUsuario != null) {
            this.usuariosActivos.remove(nombreUsuario);
            System.out.println("🔌 Usuario " + nombreUsuario + " eliminado de la lista de activos.");
        }
    }

    public void asignarJugadorASala(AtenderCliente cliente) {
        synchronized (this.salas) {
            for (SalaJuego sala : this.salas) {
                if (!sala.estaLlena() && !sala.estaEnCurso()) {
                    sala.anadirJugador(cliente);
                    System.out.println("Jugador asignado a Sala " + sala.getIdSala());
                    return;
                }
            }
            SalaJuego nuevaSala = new SalaJuego(this);
            this.salas.add(nuevaSala);
            nuevaSala.anadirJugador(cliente);
            System.out.println("🏠 Nueva Sala creada (" + nuevaSala.getIdSala() + "). Jugador asignado.");
        }
    }

    public void salaFinalizada(SalaJuego sala) {
        synchronized (this.salas) {
            this.salas.remove(sala);
            System.out.println("🗑️ Sala " + sala.getIdSala() + " eliminada. Salas activas: " + this.salas.size());
        }
    }

    public void eliminarManejadorCliente(AtenderCliente manejadorCliente) {
        this.clientes.remove(manejadorCliente);
    }

    public static void main(String[] args) {
        Servidor servidor = new Servidor(5000);
        servidor.iniciar();
    }
}
