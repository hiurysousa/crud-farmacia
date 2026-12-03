package controller;

import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.util.StringConverter;
import model.*;
import service.ClienteService;
import service.EstoqueService;
import service.FuncionarioService;
import service.ProdutoService;
import service.ReceitaService;
import service.VendaService;

import java.math.BigDecimal;
import java.net.URL;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;

public class VendaController implements Initializable {

    @FXML private ComboBox<Produto> cbPesquisaProduto;
    @FXML private Label lblDetalhesProduto;
    @FXML private ComboBox<LoteEstoque> cbLoteDisponivel;
    @FXML private Spinner<Integer> spQtdItem;
    @FXML private Button btnAdicionarItem;

    @FXML private TableView<ItemVenda> tabelaItensVenda;
    @FXML private TableColumn<ItemVenda, String> colItemProduto;
    @FXML private TableColumn<ItemVenda, String> colItemLote;
    @FXML private TableColumn<ItemVenda, Number> colItemQtd;
    @FXML private TableColumn<ItemVenda, String> colItemUnitario;
    @FXML private TableColumn<ItemVenda, String> colItemSubtotal;
    @FXML private Button btnRemoverItem;

    @FXML private Label lblNumeroVenda;
    @FXML private Label lblNomeCliente;
    @FXML private Button btnIdentificarCliente;
    @FXML private Label lblInfoReceita;
    @FXML private Button btnVincularReceita;
    @FXML private ComboBox<Funcionario> cbFarmaceutico;

    @FXML private Label lblTotalItens;
    @FXML private Label lblValorTotal;
    @FXML private Button btnConcluirVenda;
    @FXML private Button btnCancelarVenda;

    private final ObservableList<ItemVenda> itensVenda = FXCollections.observableArrayList();
    private ProdutoService produtoService;
    private EstoqueService estoqueService;
    private FuncionarioService funcionarioService;
    private VendaService vendaService;
    private ClienteService clienteService;
    private ReceitaService receitaService;

    private Cliente clienteSelecionado;
    private Receita receitaVinculada;
    private final DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private ProdutoService getProdutoService() {
        if (produtoService == null) produtoService = new ProdutoService();
        return produtoService;
    }

    private EstoqueService getEstoqueService() {
        if (estoqueService == null) estoqueService = new EstoqueService();
        return estoqueService;
    }

    private FuncionarioService getFuncionarioService() {
        if (funcionarioService == null) funcionarioService = new FuncionarioService();
        return funcionarioService;
    }

    private VendaService getVendaService() {
        if (vendaService == null) vendaService = new VendaService();
        return vendaService;
    }

    private ClienteService getClienteService() {
        if (clienteService == null) clienteService = new ClienteService();
        return clienteService;
    }

    private ReceitaService getReceitaService() {
        if (receitaService == null) receitaService = new ReceitaService();
        return receitaService;
    }

    @Override
    public void initialize(URL url, ResourceBundle resourceBundle) {
        spQtdItem.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 100, 1));
        configurarColunas();
        carregarProdutos();
        carregarFarmaceuticos();
        configurarSelecaoProduto();
        atualizarTotais();
    }

    private void configurarColunas() {
        colItemProduto.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().getProduto() != null ? cell.getValue().getProduto().getNome() : ""));
        colItemLote.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().getLote() != null ? cell.getValue().getLote().getNumeroLote() : ""));
        colItemQtd.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getQuantidade()));
        colItemUnitario.setCellValueFactory(cell -> 
                new SimpleStringProperty(String.format("R$ %.2f", cell.getValue().getValorUnitario())));
        colItemSubtotal.setCellValueFactory(cell -> 
                new SimpleStringProperty(String.format("R$ %.2f", cell.getValue().getSubtotal())));
        
        tabelaItensVenda.setItems(itensVenda);
    }

    private void carregarProdutos() {
        try {
            List<Produto> produtos = getProdutoService().listarTodos();
            cbPesquisaProduto.setItems(FXCollections.observableArrayList(produtos));
            cbPesquisaProduto.setConverter(new StringConverter<>() {
                @Override
                public String toString(Produto p) {
                    return p != null ? p.getNome() + " (R$ " + p.getPreco() + ")" : "";
                }
                @Override
                public Produto fromString(String s) {
                    if (s == null || s.isBlank()) return null;
                    String termo = s.trim().toLowerCase();
                    return cbPesquisaProduto.getItems().stream()
                            .filter(p -> toString(p).equalsIgnoreCase(s.trim())
                                    || (p.getNome() != null && p.getNome().toLowerCase().contains(termo))
                                    || (p.getCodigoBarras() != null && p.getCodigoBarras().equalsIgnoreCase(s.trim())))
                            .findFirst()
                            .orElse(null);
                }
            });
        } catch (Throwable e) {
            e.printStackTrace();
        }
    }

    private void carregarFarmaceuticos() {
        try {
            List<Farmaceutico> farms = getFuncionarioService().listarFarmaceuticosAtivos();
            cbFarmaceutico.setItems(FXCollections.observableArrayList(farms));
            cbFarmaceutico.setConverter(new StringConverter<>() {
                @Override
                public String toString(Funcionario f) {
                    if (f == null) return "";
                    if (f instanceof Farmaceutico farm && farm.getCrf() != null) {
                        return farm.getNome() + " (CRF: " + farm.getCrf() + ")";
                    }
                    return f.getNome() + (f.getCargo() != null ? " - " + f.getCargo() : "");
                }
                @Override
                public Funcionario fromString(String s) { return null; }
            });
        } catch (Throwable e) {
            e.printStackTrace();
        }
    }

    private void configurarSelecaoProduto() {
        cbPesquisaProduto.getSelectionModel().selectedItemProperty().addListener((obs, antigo, produto) -> {
            if (produto != null) {
                lblDetalhesProduto.setText(produto.getNome() + " • R$ " + produto.getPreco());
                carregarLotesDoProduto(produto);
            } else {
                cbLoteDisponivel.getItems().clear();
                lblDetalhesProduto.setText("Selecione um produto");
            }
        });
    }

    private void carregarLotesDoProduto(Produto p) {
        try {
            List<LoteEstoque> lotes = getEstoqueService().listarLotesDisponiveis(p.getId());
            cbLoteDisponivel.setItems(FXCollections.observableArrayList(lotes));
            cbLoteDisponivel.setConverter(new StringConverter<>() {
                @Override
                public String toString(LoteEstoque l) {
                    if (l == null) return "";
                    String data = l.getDataValidade() != null ? l.getDataValidade().format(formatter) : "";
                    return l.getNumeroLote() + " • Validade " + data + " • Qtd: " + l.getQuantidade();
                }
                @Override
                public LoteEstoque fromString(String s) { return null; }
            });
            if (!lotes.isEmpty()) {
                cbLoteDisponivel.getSelectionModel().selectFirst();
            }
        } catch (Throwable ignored) {}
    }

    @FXML
    public void adicionarItem() {
        Produto p = cbPesquisaProduto.getValue();
        LoteEstoque lote = cbLoteDisponivel.getValue();
        int qtd = spQtdItem.getValue();

        if (p == null || lote == null || qtd <= 0) {
            Alert alert = new Alert(Alert.AlertType.WARNING, "Selecione o produto, o lote e a quantidade!");
            alert.showAndWait();
            return;
        }

        ItemVenda item = new ItemVenda(null, p, lote, qtd, p.getPreco());
        itensVenda.add(item);
        atualizarTotais();
    }

    @FXML
    public void removerItemSelecionado() {
        ItemVenda item = tabelaItensVenda.getSelectionModel().getSelectedItem();
        if (item != null) {
            itensVenda.remove(item);
            atualizarTotais();
        }
    }

    private void atualizarTotais() {
        int totalQtd = itensVenda.stream().mapToInt(ItemVenda::getQuantidade).sum();
        BigDecimal totalValor = itensVenda.stream()
                .map(ItemVenda::getSubtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        lblTotalItens.setText(String.valueOf(totalQtd));
        lblValorTotal.setText(String.format("R$ %.2f", totalValor));
    }

    @FXML
    public void identificarCliente() {
        try {
            List<Cliente> clientes = getClienteService().listarTodos().stream()
                    .filter(Cliente::isAtivo)
                    .toList();
            if (clientes.isEmpty()) {
                new Alert(Alert.AlertType.INFORMATION, "Nenhum cliente ativo cadastrado no sistema.").showAndWait();
                return;
            }

            ChoiceDialog<Cliente> dialog = new ChoiceDialog<>(clienteSelecionado != null ? clienteSelecionado : clientes.get(0), clientes);
            dialog.setTitle("Identificar Cliente");
            dialog.setHeaderText("Selecione o cliente para vincular à venda");
            dialog.setContentText("Cliente:");
            dialog.getItems().forEach(c -> {}); // garante inicialização

            dialog.showAndWait().ifPresent(cli -> {
                this.clienteSelecionado = cli;
                lblNomeCliente.setText(cli.getNome() + " (CPF: " + cli.getCpf() + ")");
            });
        } catch (Exception ex) {
            new Alert(Alert.AlertType.ERROR, "Erro ao buscar clientes: " + ex.getMessage()).showAndWait();
        }
    }

    @FXML
    public void vincularReceita() {
        try {
            if (clienteSelecionado == null) {
                new Alert(Alert.AlertType.WARNING, "Por favor, identifique o cliente antes de vincular uma receita!").showAndWait();
                return;
            }

            List<Receita> receitas = getReceitaService().listarPorCliente(clienteSelecionado.getId());
            if (receitas.isEmpty()) {
                new Alert(Alert.AlertType.INFORMATION, "Nenhuma receita encontrada para o cliente " + clienteSelecionado.getNome()).showAndWait();
                return;
            }

            ChoiceDialog<Receita> dialog = new ChoiceDialog<>(receitaVinculada != null ? receitaVinculada : receitas.get(0), receitas);
            dialog.setTitle("Vincular Receita Médica");
            dialog.setHeaderText("Selecione a receita médica do cliente " + clienteSelecionado.getNome());
            dialog.setContentText("Receita:");

            dialog.showAndWait().ifPresent(rec -> {
                this.receitaVinculada = rec;
                lblInfoReceita.setText("Receita " + rec.getNumero() + " (" + rec.getNomeMedico() + ")");
            });
        } catch (Exception ex) {
            new Alert(Alert.AlertType.ERROR, "Erro ao buscar receitas: " + ex.getMessage()).showAndWait();
        }
    }

    @FXML
    public void concluirVenda() {
        if (itensVenda.isEmpty()) {
            new Alert(Alert.AlertType.WARNING, "Adicione ao menos um item à venda!").showAndWait();
            return;
        }

        try {
            List<Funcionario> funcs = getFuncionarioService().listarTodos();
            if (funcs.isEmpty()) {
                throw new IllegalStateException("Nenhum funcionário cadastrado no sistema.");
            }
            Funcionario vendedor = funcs.get(0);

            Venda venda = new Venda(vendedor);
            venda.setCliente(clienteSelecionado);
            venda.setItens(new ArrayList<>(itensVenda));
            if (cbFarmaceutico.getValue() instanceof Farmaceutico farm) {
                venda.setFarmaceutico(farm);
            }
            venda.setReceita(receitaVinculada);

            getVendaService().finalizarVenda(venda);

            Alert ok = new Alert(Alert.AlertType.INFORMATION, "Venda realizada com sucesso!");
            ok.showAndWait();
            cancelarVenda();
        } catch (Exception ex) {
            Alert erro = new Alert(Alert.AlertType.ERROR, "Erro ao concluir venda: " + ex.getMessage());
            erro.showAndWait();
        }
    }

    @FXML
    public void cancelarVenda() {
        itensVenda.clear();
        cbPesquisaProduto.getSelectionModel().clearSelection();
        cbLoteDisponivel.getItems().clear();
        cbFarmaceutico.getSelectionModel().clearSelection();
        spQtdItem.getValueFactory().setValue(1);
        lblNomeCliente.setText("Não identificado");
        clienteSelecionado = null;
        lblInfoReceita.setText("Nenhuma vinculada");
        receitaVinculada = null;
        atualizarTotais();
    }
}
