package dao;

import model.Receita;
import java.util.List;
import java.util.Optional;

public interface ReceitaDAO {

    // Salva receita e itens em uma única transação
    void inserir(Receita receita);

    void atualizar(Receita receita);

    Optional<Receita> buscarPorId(Long id);

    Optional<Receita> buscarPorNumero(String numero);

    List<Receita> listarPorCliente(Long clienteId);

    List<Receita> listarTodas();
}