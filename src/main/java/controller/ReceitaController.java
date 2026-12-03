package controller;

import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.*;
import javafx.util.StringConverter;
import model.Cliente;
import model.ItemReceita;
import model.Medicamento;
import model.Receita;
import service.ClienteService;
import service.ProdutoService;
import service.ReceitaService;

import java.net.URL;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;

public class ReceitaController implements Initializable {

    @FXML private TextField txtBuscaReceita;
    @FXML private Button btnNovaReceita;

    @FXML private TableView<Receita> tabelaReceitas;
    @FXML private TableColumn<Receita, String> colNumero;
    @FXML private TableColumn<Receita, String> colCliente;
    @FXML private TableColumn<Receita, String> colEmissao;

    @FXML private ComboBox<Cliente> cbClienteReceita;
    @FXML private TextField txtNumeroReceita;
    @FXML private DatePicker dpDataEmissao;
    @FXML private TextField txtCrmMedico;
    @FXML private TextField txtNomeMedico;

    @FXML private ComboBox<Medicamento> cbMedicamento;
    @FXML private Spinner<Integer> spQtdPrescrita;
    @FXML private Button btnAdicionarMedicamento;

    @FXML private TableView<ItemReceita> tabelaItensPrescritos;
    @FXML private TableColumn<ItemReceita, String> colPrescritoMed;
    @FXML private TableColumn<ItemReceita, Number> colPrescritoQtd;
    @FXML private Button btnRemoverPrescricao;

    @FXML private Label lblSituacaoRetencao;
    @FXML private Button btnCancelarReceita;
    @FXML private Button btnSalvarReceita;

    private ReceitaService receitaService;
    private ClienteService clienteService;
    private ProdutoService produtoService;

    private final ObservableList<Receita> listaReceitas = FXCollections.observableArrayList();
    private final ObservableList<ItemReceita> itensPrescritos = FXCollections.observableArrayList();
    private FilteredList<Receita> filtroReceitas;
    private final DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private Receita receitaSelecionada;

    private ReceitaService getReceitaService() {
        if (receitaService == null) receitaService = new ReceitaService();
        return receitaService;
    }

    private ClienteService getClienteService() {
        if (clienteService == null) clienteService = new ClienteService();
        return clienteService;
    }

    private ProdutoService getProdutoService() {
        if (produtoService == null) produtoService = new ProdutoService();
        return produtoService;
    }

    @Override
    public void initialize(URL url, ResourceBundle resourceBundle) {
        spQtdPrescrita.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 50, 1));
        configurarColunas();
        carregarCombos();
        carregarReceitas();
        configurarFiltro();
        configurarSelecao();
    }

    private void configurarColunas() {
        colNumero.setCellValueFactory(r -> new SimpleStringProperty(r.getValue().getNumero()));
        colCliente.setCellValueFactory(r -> new SimpleStringProperty(
                r.getValue().getCliente() != null ? r.getValue().getCliente().getNome() : ""));
        colEmissao.setCellValueFactory(r -> new SimpleStringProperty(
                r.getValue().getDataEmissao() != null ? r.getValue().getDataEmissao().format(formatter) : ""));

        colPrescritoMed.setCellValueFactory(i -> new SimpleStringProperty(
                i.getValue().getMedicamento() != null ? i.getValue().getMedicamento().getNome() : ""));
        colPrescritoQtd.setCellValueFactory(i -> new SimpleIntegerProperty(i.getValue().getQuantidadePrescrita()));
        tabelaItensPrescritos.setItems(itensPrescritos);
    }

    private void carregarCombos() {
        try {
            List<Cliente> clientes = getClienteService().listarTodos().stream()
                    .filter(Cliente::isAtivo)
                    .toList();
            cbClienteReceita.setItems(FXCollections.observableArrayList(clientes));
            cbClienteReceita.setConverter(new StringConverter<>() {
                @Override
                public String toString(Cliente c) { return c != null ? c.getNome() : ""; }
                @Override
                public Cliente fromString(String s) { return null; }
            });

            List<Medicamento> medicamentos = getProdutoService().listarTodos().stream()
                    .filter(p -> p instanceof Medicamento)
                    .map(p -> (Medicamento) p)
                    .toList();
            cbMedicamento.setItems(FXCollections.observableArrayList(medicamentos));
            cbMedicamento.setConverter(new StringConverter<>() {
                @Override
                public String toString(Medicamento m) { return m != null ? m.getNome() : ""; }
                @Override
                public Medicamento fromString(String s) { return null; }
            });
        } catch (Throwable ignored) {}
    }

    private void carregarReceitas() {
        try {
            listaReceitas.clear();
            listaReceitas.addAll(getReceitaService().listarTodas());
            filtroReceitas = new FilteredList<>(listaReceitas, r -> true);
            tabelaReceitas.setItems(filtroReceitas);
        } catch (Throwable ignored) {
            filtroReceitas = new FilteredList<>(listaReceitas, r -> true);
            tabelaReceitas.setItems(filtroReceitas);
        }
    }

    private void configurarFiltro() {
        txtBuscaReceita.textProperty().addListener((obs, o, n) -> {
            String b = n != null ? n.toLowerCase().trim() : "";
            if (filtroReceitas != null) {
                filtroReceitas.setPredicate(r -> b.isEmpty() ||
                        (r.getNumero() != null && r.getNumero().toLowerCase().contains(b)) ||
                        (r.getCliente() != null && r.getCliente().getNome().toLowerCase().contains(b)));
            }
        });
    }

    private void configurarSelecao() {
        tabelaReceitas.getSelectionModel().selectedItemProperty().addListener((obs, o, r) -> {
            if (r != null) {
                receitaSelecionada = r;
                txtNumeroReceita.setText(r.getNumero());
                dpDataEmissao.setValue(r.getDataEmissao());
                txtCrmMedico.setText(r.getCrmMedico());
                txtNomeMedico.setText(r.getNomeMedico());
                if (r.getCliente() != null) {
                    for (Cliente c : cbClienteReceita.getItems()) {
                        if (c.getId().equals(r.getCliente().getId())) {
                            cbClienteReceita.getSelectionModel().select(c);
                            break;
                        }
                    }
                }
                itensPrescritos.clear();
                if (r.getItens() != null) {
                    itensPrescritos.addAll(r.getItens());
                }
                lblSituacaoRetencao.setText(r.isRetida() ? "Situação: retida" : "Situação: não retida");
            }
        });
    }

    @FXML
    public void adicionarMedicamentoPrescrito() {
        Medicamento med = cbMedicamento.getValue();
        int qtd = spQtdPrescrita.getValue();
        if (med != null && qtd > 0) {
            ItemReceita item = new ItemReceita(null, med, qtd);
            itensPrescritos.add(item);
        }
    }

    @FXML
    public void removerMedicamentoPrescrito() {
        ItemReceita item = tabelaItensPrescritos.getSelectionModel().getSelectedItem();
        if (item != null) {
            itensPrescritos.remove(item);
        }
    }

    @FXML
    public void limparParaNovaReceita() {
        receitaSelecionada = null;
        tabelaReceitas.getSelectionModel().clearSelection();
        cbClienteReceita.getSelectionModel().clearSelection();
        txtNumeroReceita.clear();
        dpDataEmissao.setValue(null);
        txtCrmMedico.clear();
        txtNomeMedico.clear();
        cbMedicamento.getSelectionModel().clearSelection();
        spQtdPrescrita.getValueFactory().setValue(1);
        itensPrescritos.clear();
        lblSituacaoRetencao.setText("Situação: não retida");
    }

    @FXML
    public void salvarReceita() {
        try {
            Cliente cli = cbClienteReceita.getValue();
            String num = txtNumeroReceita.getText();
            LocalDate data = dpDataEmissao.getValue();
            String medico = txtNomeMedico.getText();
            String crm = txtCrmMedico.getText();
            boolean retida = receitaSelecionada != null && receitaSelecionada.isRetida();

            Receita rec = new Receita(cli, num, data, medico, crm, retida);
            for (ItemReceita it : itensPrescritos) {
                rec.adicionarItem(it.getMedicamento(), it.getQuantidadePrescrita());
            }

            if (receitaSelecionada == null) {
                getReceitaService().registrar(rec);
            } else {
                rec.setId(receitaSelecionada.getId());
                getReceitaService().atualizar(rec);
            }

            carregarReceitas();
            limparParaNovaReceita();
        } catch (Exception ex) {
            new Alert(Alert.AlertType.ERROR, ex.getMessage()).showAndWait();
        }
    }

    @FXML
    public void cancelarReceita() {
        limparParaNovaReceita();
    }
}
