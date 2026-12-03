package com.cti.provedor;
import com.cti.provedor.model.*;
import com.cti.provedor.repository.UsuarioRepository;
import com.cti.provedor.config.JwtService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.lang.NonNull;
import org.springframework.security.crypto.password.PasswordEncoder;
import java.net.URI;
import java.net.http.*;
import static java.util.Objects.requireNonNull;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:auth;DB_CLOSE_DELAY=-1", "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.sql.init.mode=never", "spring.datasource.username=sa", "spring.datasource.password=", "spring.jpa.hibernate.ddl-auto=create-drop",
    "app.jwt.secret-base64=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=", "app.jwt.expiration-minutes=17",
    "app.cors.allowed-origins=http://localhost:5173, http://localhost:4173", "ADMIN_EMAIL=", "ADMIN_PASSWORD="
})
class AuthIntegrationTest {
    @LocalServerPort int port;
    @Autowired UsuarioRepository repository;
    @Autowired PasswordEncoder encoder;
    @Autowired JwtService jwt;
    HttpClient client = HttpClient.newHttpClient();
    @BeforeEach void limpar() { repository.deleteAll(); }
    HttpResponse<String> request(String method, String path, String body, String token) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        if (token != null) builder.header("Authorization", "Bearer " + token);
        builder.header("Content-Type", "application/json");
        return client.send(builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }
    @NonNull Usuario user(String email, PerfilUsuario perfil) {
        Usuario u = new Usuario(); u.setNome("Teste"); u.setEmail(email); u.setSenhaHash(encoder.encode("senha123"));
        u.setPerfil(perfil); u.setStatus(StatusUsuario.ATIVO); return repository.saveAndFlush(u);
    }
    @Test void filtraUsuariosEPadronizaErros() throws Exception {
        Usuario admin = user("filtro@example.com", PerfilUsuario.ADMIN);
        Usuario bloqueado = user("bloqueado@example.com", PerfilUsuario.USER);
        bloqueado.setStatus(StatusUsuario.BLOQUEADO); repository.saveAndFlush(bloqueado);
        String token = jwt.gerar(admin);
        var filtrada = request("GET", "/api/admin/usuarios?status=BLOQUEADO", null, token);
        assertEquals(200, filtrada.statusCode());
        var json = new com.fasterxml.jackson.databind.ObjectMapper();
        var lista = json.readTree(filtrada.body());
        assertEquals(1, lista.size());
        assertEquals("bloqueado@example.com", lista.get(0).get("email").asText());
        assertEquals(400, request("GET", "/api/admin/usuarios?status=INEXISTENTE", null, token).statusCode());
        assertEquals(405, request("PUT", "/api/auth/login", "{}", token).statusCode());
        assertEquals(404, request("GET", "/api/rota-inexistente", null, token).statusCode());
        var invalido = request("POST", "/api/auth/register", "{\"nome\":\"\",\"email\":\"errado\",\"senha\":\"x\"}", null);
        assertEquals(400, invalido.statusCode());
        var campos = json.readTree(invalido.body()).get("campos");
        assertTrue(campos.has("nome")); assertTrue(campos.has("email")); assertTrue(campos.has("senha"));
    }
    @Test void cadastroEExpiracaoDoLogin() throws Exception {
        var resposta = request("POST", "/auth/register", """
            {"nome":"Clara","email":"clara@example.com","senha":"senha123"}
            """, null);
        assertEquals(201, resposta.statusCode());
        var json = new com.fasterxml.jackson.databind.ObjectMapper();
        var cadastro = json.readTree(resposta.body());
        assertFalse(cadastro.get("criadoEm").isNull());
        var usuario = repository.findByEmailIgnoreCase("clara@example.com").orElseThrow();
        usuario.setStatus(StatusUsuario.ATIVO); repository.saveAndFlush(usuario);
        var login = request("POST", "/auth/login", "{\"email\":\"clara@example.com\",\"senha\":\"senha123\"}", null);
        assertEquals(200, login.statusCode());
        var dados = json.readTree(login.body());
        assertEquals(17 * 60L, dados.get("expiraEmSegundos").asLong());
    }
    @Test void cadastroLoginEAprovacao() throws Exception {
        String cadastro = "{\"nome\":\"Ana\",\"email\":\"Ana@example.com\",\"senha\":\"senha123\",\"perfil\":\"ADMIN\",\"status\":\"ATIVO\"}";
        var res = request("POST", "/auth/register", cadastro, null);
        assertEquals(201, res.statusCode()); assertTrue(res.body().contains("PENDENTE")); assertFalse(res.body().contains("senha"));
        Usuario ana = repository.findByEmailIgnoreCase("ana@example.com").orElseThrow();
        assertEquals(PerfilUsuario.USER, ana.getPerfil()); assertTrue(encoder.matches("senha123", ana.getSenhaHash()));
        var duplicado = request("POST", "/auth/register", cadastro, null);
        assertEquals(409, duplicado.statusCode()); assertTrue(duplicado.body().contains("EMAIL_JA_CADASTRADO"));
        String login = "{\"email\":\"ANA@example.com\",\"senha\":\"senha123\"}";
        assertEquals(403, request("POST", "/auth/login", login, null).statusCode());
        Usuario admin = user("admin@example.com", PerfilUsuario.ADMIN);
        assertEquals(200, request("PATCH", "/admin/usuarios/" + ana.getId() + "/status", "{\"status\":\"ATIVO\"}", jwt.gerar(admin)).statusCode());
        res = request("POST", "/auth/login", login, null); assertEquals(200, res.statusCode()); assertTrue(res.body().contains("token"));
        assertEquals(401, request("POST", "/auth/login", login.replace("senha123", "errada"), null).statusCode());
    }
    @Test void administradorClassificaCadastroEProtegePermissoes() throws Exception {
        Usuario admin = user("admin@example.com", PerfilUsuario.ADMIN);
        Usuario novo = user("novo@example.com", PerfilUsuario.USER);
        novo.setStatus(StatusUsuario.PENDENTE); repository.saveAndFlush(novo);
        String tokenAdmin = jwt.gerar(admin);
        String rota = "/admin/usuarios/" + novo.getId() + "/status";
        assertEquals(200, request("PATCH", rota, "{\"status\":\"ATIVO\",\"perfil\":\"ADMIN\"}", tokenAdmin).statusCode());
        novo = repository.findById(requireNonNull(novo.getId())).orElseThrow();
        assertEquals(PerfilUsuario.ADMIN, novo.getPerfil());
        assertEquals(StatusUsuario.ATIVO, novo.getStatus());
        String tokenNovo = jwt.gerar(novo);
        assertEquals(200, request("GET", "/admin/usuarios", null, tokenNovo).statusCode());
        assertEquals(400, request("PATCH", rota, "{\"status\":\"ATIVO\",\"perfil\":\"INVALIDO\"}", tokenAdmin).statusCode());
        assertEquals(409, request("PATCH", rota, "{\"status\":\"ATIVO\",\"perfil\":\"USER\"}", tokenNovo).statusCode());
        assertEquals(200, request("PATCH", rota, "{\"status\":\"ATIVO\",\"perfil\":\"USER\"}", tokenAdmin).statusCode());
        assertEquals(403, request("GET", "/admin/usuarios", null, tokenNovo).statusCode());
        assertEquals(403, request("PATCH", "/admin/usuarios/" + admin.getId() + "/status", "{\"status\":\"ATIVO\",\"perfil\":\"ADMIN\"}", tokenNovo).statusCode());
        assertEquals(409, request("PATCH", "/admin/usuarios/" + admin.getId() + "/status", "{\"status\":\"ATIVO\",\"perfil\":\"USER\"}", tokenAdmin).statusCode());
    }
    @Test void protegeRotasERevogaBloqueado() throws Exception {
        assertEquals(200, request("GET", "/api/health", null, null).statusCode());
        assertEquals(401, request("GET", "/api/admin/usuarios", null, null).statusCode());
        assertEquals(200, request("GET", "/api/publico", null, null).statusCode());
        assertEquals(401, request("GET", "/clientes", null, null).statusCode());
        assertEquals(401, request("GET", "/auth/me", null, "invalido").statusCode());
        Usuario u = user("user@example.com", PerfilUsuario.USER); String token = jwt.gerar(u);
        assertEquals(200, request("GET", "/auth/me", null, token).statusCode());
        assertEquals(403, request("GET", "/admin/usuarios", null, token).statusCode());
        assertEquals(403, request("GET", "/api/admin/usuarios", null, token).statusCode());
        assertEquals(403, request("DELETE", "/clientes/1", null, token).statusCode());
        u.setStatus(StatusUsuario.BLOQUEADO); repository.saveAndFlush(u);
        assertEquals(401, request("GET", "/auth/me", null, token).statusCode());
    }
    @Test void loginLocalSemSenhaFoiDesativado() throws Exception {
        Usuario admin = user("admin@cti.com", PerfilUsuario.ADMIN);
        assertEquals(401, request("POST", "/auth/login-local", null, null).statusCode());
        assertEquals(404, request("POST", "/auth/login-local", null, jwt.gerar(admin)).statusCode());
    }
    @Test void consultaAdministradorComPrefixoApiEContaRemovida() throws Exception {
        Usuario admin = user("admin@example.com", PerfilUsuario.ADMIN);
        String token = jwt.gerar(admin);
        assertEquals(200, request("GET", "/api/admin/usuarios", null, token).statusCode());
        repository.delete(admin);
        assertEquals(401, request("GET", "/auth/me", null, token).statusCode());
    }
    @Test void excluiContaSemReativarTokenSeEmailForRecadastrado() throws Exception {
        Usuario admin = user("admin@example.com", PerfilUsuario.ADMIN);
        Usuario alvo = user("alvo@example.com", PerfilUsuario.USER);
        String tokenAdmin = jwt.gerar(admin);
        String tokenAlvo = jwt.gerar(alvo);
        String rota = "/api/admin/usuarios/" + alvo.getId();

        assertEquals(401, request("DELETE", rota, null, null).statusCode());
        assertEquals(403, request("DELETE", rota, null, tokenAlvo).statusCode());
        assertEquals(409, request("DELETE", "/admin/usuarios/" + admin.getId(), null, tokenAdmin).statusCode());
        assertEquals(204, request("DELETE", rota, null, tokenAdmin).statusCode());
        assertFalse(repository.existsById(requireNonNull(alvo.getId())));
        assertEquals(404, request("DELETE", rota, null, tokenAdmin).statusCode());
        assertEquals(401, request("GET", "/auth/me", null, tokenAlvo).statusCode());

        Usuario novaConta = user(alvo.getEmail(), PerfilUsuario.USER);
        assertEquals(401, request("GET", "/auth/me", null, tokenAlvo).statusCode());
        assertEquals(200, request("GET", "/auth/me", null, jwt.gerar(novaConta)).statusCode());
    }
    @Test void rejeitaTokenExpiradoAdulteradoESenhaLongaEmBytes() throws Exception {
        Usuario u = user("user@example.com", PerfilUsuario.USER);
        var key = io.jsonwebtoken.security.Keys.hmacShaKeyFor(io.jsonwebtoken.io.Decoders.BASE64.decode("MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="));
        String expired = io.jsonwebtoken.Jwts.builder().subject(u.getEmail())
            .expiration(java.util.Date.from(java.time.Instant.now().minusSeconds(120))).signWith(key).compact();
        assertEquals(401, request("GET", "/auth/me", null, expired).statusCode());
        String token = jwt.gerar(u); int dot = token.lastIndexOf('.') + 1;
        String adulterado = token.substring(0,dot) + (token.charAt(dot) == 'A' ? "B" : "A") + token.substring(dot+1);
        assertEquals(401, request("GET", "/auth/me", null, adulterado).statusCode());
        String senha = "\u00e9".repeat(40);
        assertEquals(400, request("POST", "/auth/register", "{\"nome\":\"Teste\",\"email\":\"novo@example.com\",\"senha\":\""+senha+"\"}", null).statusCode());
    }
    @Test void validaCamposCORSENaoBloqueiaProprioAdmin() throws Exception {
        assertEquals(400, request("POST", "/auth/register", "{}", null).statusCode());
        Usuario admin = user("admin@example.com", PerfilUsuario.ADMIN); String token = jwt.gerar(admin);
        assertEquals(409, request("PATCH", "/admin/usuarios/"+admin.getId()+"/status", "{\"status\":\"BLOQUEADO\"}", token).statusCode());
        var preflight = HttpRequest.newBuilder(URI.create("http://localhost:"+port+"/auth/login"))
            .header("Origin", "http://localhost:4173").header("Access-Control-Request-Method", "POST")
            .header("Access-Control-Request-Headers", "content-type,authorization").method("OPTIONS", HttpRequest.BodyPublishers.noBody()).build();
        var res = client.send(preflight, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, res.statusCode()); assertEquals("http://localhost:4173", res.headers().firstValue("Access-Control-Allow-Origin").orElseThrow());
    }
}
