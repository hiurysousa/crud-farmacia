package dao;

import model.Cosmetico;
import model.Medicamento;
import model.Produto;

import java.util.List;
import java.util.Optional;

public interface ProdutoDAO {

    void inserir(Produto produto);

    void atualizar(Produto produto);

    // Desativação lógica (ativo = false)
    void desativar(Long id);

    Optional<Produto> buscarPorId(Long id);

    Optional<Produto> buscarPorCodigoBarras(String codigoBarras);

    List<Produto> listarTodos();

    List<Produto> buscarPorNome(String nome);

    List<Medicamento> buscarPorPrincipioAtivo(String principioAtivo);
}