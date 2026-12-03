package dao;

import model.LoteEstoque;
import java.util.List;
import java.util.Optional;

public interface LoteEstoqueDAO {

    void inserir(LoteEstoque lote);

    void atualizar(LoteEstoque lote);

    void desativar(Long id);

    Optional<LoteEstoque> buscarPorId(Long id);

    Optional<LoteEstoque> buscarPorProdutoENumero(Long produtoId, String numeroLote);

    List<LoteEstoque> listarPorProduto(Long produtoId);

    // Lotes ativos, válidos e com saldo > 0, ordenados por validade crescente (FEFO)
    List<LoteEstoque> listarDisponiveisPorProduto(Long produtoId);

    List<LoteEstoque> listarVencidos();
}