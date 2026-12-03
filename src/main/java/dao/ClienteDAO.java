package dao;

import model.Cliente;

import java.util.List;
import java.util.Optional;

public interface ClienteDAO {

    void inserir(Cliente cliente);

    void atualizar(Cliente cliente);

    // Desativação lógica (ativo = false) para preservar histórico
    void desativar(Long id);

    Optional<Cliente> buscarPorId(Long id);

    Optional<Cliente> buscarPorCpf(String cpf);

    List<Cliente> listarTodos();

    List<Cliente> buscarPorNome(String nome);
}
