package dao;

import model.Venda;
import model.enums.StatusVenda;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface VendaDAO {

    void inserir(Venda venda);

    void atualizarStatus(Long id, StatusVenda status);

    // Retorna a venda com todas as associações e itens carregados
    Optional<Venda> buscarPorId(Long id);

    List<Venda> listarTodas();

    List<Venda> listarPorPeriodo(LocalDateTime inicio, LocalDateTime fim);

    List<Venda> listarPorCliente(Long clienteId);
}