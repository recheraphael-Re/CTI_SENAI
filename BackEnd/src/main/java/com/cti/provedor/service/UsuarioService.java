package com.cti.provedor.service;
import com.cti.provedor.model.*;
import com.cti.provedor.dto.*;
import com.cti.provedor.repository.UsuarioRepository;
import com.cti.provedor.config.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import java.util.Comparator;
import java.util.List;
@Service
public class UsuarioService {
    private final UsuarioRepository repository;
    public UsuarioService(UsuarioRepository repository) { this.repository = repository; }
    public List<UsuarioDto> listar(com.cti.provedor.model.StatusUsuario status) {
        return repository.findAll().stream().filter(u -> status == null || u.getStatus() == status)
            .sorted(Comparator.comparing((Usuario u) -> u.getCriadoEm(),
                Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(u -> u.getId(), Comparator.reverseOrder()))
            .map(UsuarioDto::de).toList();
    }
    public UsuarioDto atual(String email) {
        return UsuarioDto.de(repository.findByEmailIgnoreCase(email)
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "NAO_AUTENTICADO", "Usuário não encontrado")));
    }
    @Transactional
    public UsuarioDto alterar(Long id, StatusUsuario status, PerfilUsuario perfil, String emailAdmin) {
        // Serializa alteracoes de status para proteger o ultimo administrador ativo.
        List<Usuario> usuarios = repository.buscarParaAdministracao();
        Usuario admin = exigirAdminAtivo(usuarios, emailAdmin);
        Usuario alvo = usuarios.stream().filter(u -> u.getId().equals(id)).findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USUARIO_NAO_ENCONTRADO", "Usuario nao encontrado"));
        PerfilUsuario novoPerfil = perfil == null ? alvo.getPerfil() : perfil;
        boolean removeAdminAtivo = alvo.getPerfil() == PerfilUsuario.ADMIN && alvo.getStatus() == StatusUsuario.ATIVO
            && (novoPerfil != PerfilUsuario.ADMIN || status != StatusUsuario.ATIVO);
        if (status == StatusUsuario.PENDENTE ||
            (alvo.getId().equals(admin.getId()) && (status != StatusUsuario.ATIVO || novoPerfil != PerfilUsuario.ADMIN)) ||
            (removeAdminAtivo && usuarios.stream().filter(u -> u.getPerfil() == PerfilUsuario.ADMIN && u.getStatus() == StatusUsuario.ATIVO).count() <= 1))
            throw new ApiException(HttpStatus.CONFLICT, "ALTERACAO_NAO_PERMITIDA", "Nao e permitido retirar o proprio acesso de administrador nem remover o ultimo administrador ativo");
        alvo.setPerfil(novoPerfil);
        alvo.setStatus(status); return UsuarioDto.de(repository.save(alvo));
    }

    @Transactional
    public void excluir(Long id, String emailAdmin) {
        // Usa a mesma ordem de bloqueio das alterações de perfil e status.
        List<Usuario> usuarios = repository.buscarParaAdministracao();
        Usuario admin = exigirAdminAtivo(usuarios, emailAdmin);
        if (admin.getId().equals(id)) {
            throw new ApiException(HttpStatus.CONFLICT, "EXCLUSAO_NAO_PERMITIDA", "Você não pode excluir sua própria conta.");
        }
        Usuario alvo = usuarios.stream().filter(u -> u.getId().equals(id)).findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USUARIO_NAO_ENCONTRADO", "Usuário não encontrado"));
        repository.delete(alvo);
    }

    private Usuario exigirAdminAtivo(List<Usuario> usuarios, String email) {
        return usuarios.stream()
            .filter(u -> u.getEmail().equalsIgnoreCase(email)
                && u.getPerfil() == PerfilUsuario.ADMIN && u.getStatus() == StatusUsuario.ATIVO)
            .findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "ACESSO_NEGADO", "Acesso negado"));
    }
}
