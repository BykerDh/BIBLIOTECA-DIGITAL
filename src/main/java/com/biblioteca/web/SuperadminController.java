package com.biblioteca.web;

import com.biblioteca.service.*;
import com.biblioteca.patterns.behavioral.command.*;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/superadmin")
public class SuperadminController {
    private final SuperadminService gobierno;
    private final GestionCatalogoService gestion;
    private final CatalogoService catalogo;
    private final ReportesService reportes;
    private final EjecutorComandos comandos;
    public SuperadminController(SuperadminService gobierno,GestionCatalogoService gestion,CatalogoService catalogo,ReportesService reportes,EjecutorComandos comandos) {
        this.gobierno=gobierno;this.gestion=gestion;this.catalogo=catalogo;this.reportes=reportes;this.comandos=comandos;
    }
    @ModelAttribute public void datos(Model model) { model.addAttribute("resumen",gobierno.resumen()); }
    private String pantalla(Model model,String seccion) { model.addAttribute("seccion",seccion);return "superadmin"; }
    @GetMapping public String inicio(Model model) { return pantalla(model,"inicio"); }
    @GetMapping("/cuentas") public String cuentas(@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="0") int pagina,Model model) {
        model.addAttribute("cuentas",gobierno.cuentas(q,pagina));model.addAttribute("q",q);return pantalla(model,"cuentas");
    }
    @PostMapping("/cuentas/{id}/rol") public String rol(@PathVariable long id,@RequestParam String rol,@RequestParam long version,@RequestParam String motivo,RedirectAttributes flash) {
        comandos.ejecutar(new CambiarRolCommand(gobierno,id,rol,version,motivo));
        flash.addFlashAttribute("exito","Rol actualizado. Se cerraron las sesiones de esa cuenta.");return "redirect:/superadmin/cuentas";
    }
    @PostMapping("/cuentas/{id}/estado") public String estado(@PathVariable long id,@RequestParam boolean activo,@RequestParam long version,@RequestParam String motivo,RedirectAttributes flash) {
        comandos.ejecutar(new CambiarEstadoCuentaCommand(gobierno,id,activo,version,motivo));
        flash.addFlashAttribute("exito",activo?"Cuenta reactivada. Ya puede iniciar sesion nuevamente.":"Cuenta suspendida y sesiones cerradas. Su historial se conserva.");return "redirect:/superadmin/cuentas";
    }
    @GetMapping("/planes") public String planes(Model model) { model.addAttribute("politicas",gobierno.politicas());return pantalla(model,"planes"); }
    @PostMapping("/planes/{codigo}") public String plan(@PathVariable String codigo,@RequestParam int dias,@RequestParam int prestamos,@RequestParam int reservas,@RequestParam long version,@RequestParam String motivo,RedirectAttributes flash) {
        gobierno.cambiarPolitica(codigo,dias,prestamos,reservas,version,motivo);
        flash.addFlashAttribute("exito","Reglas del plan actualizadas. Las fechas de los prestamos existentes se conservan.");return "redirect:/superadmin/planes";
    }
    @GetMapping("/auditoria") public String auditoria(@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="0") int pagina,Model model) {
        model.addAttribute("resultado",gobierno.auditoria(q,pagina));model.addAttribute("columnas",gobierno.columnasAuditoria());model.addAttribute("q",q);return pantalla(model,"auditoria");
    }
    @GetMapping("/auditoria/excel") public void excel(@RequestParam(defaultValue="") String q,HttpServletResponse response) throws IOException {
        if(q.length()>200)throw new IllegalArgumentException("Busqueda demasiado larga");
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition","attachment; filename=\"biblioteca-auditoria.xlsx\"");
        response.setHeader("Cache-Control","private, no-store");gobierno.exportarAuditoria(q,response.getOutputStream());
    }
    @GetMapping("/catalogo") public String catalogo(@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="0") int pagina,Model model) {
        model.addAttribute("resultado",reportes.consultar(ReportesService.Seccion.LIBROS,q,pagina));model.addAttribute("q",q);return pantalla(model,"catalogo");
    }
    @GetMapping("/libros/{id}") public String libro(@PathVariable long id,Model model) {
        model.addAllAttributes(catalogo.datosEdicion(id));return pantalla(model,"libro");
    }
    @PostMapping("/libros/{id}/politica") public String politica(@PathVariable long id,@RequestParam long version,@RequestParam int licencias,@RequestParam String plan,@RequestParam String motivo,RedirectAttributes flash) {
        gestion.politica(id,version,licencias,plan,motivo);flash.addFlashAttribute("exito","Licencias y acceso actualizados.");return "redirect:/superadmin/libros/"+id;
    }
    @PostMapping("/libros/{id}/retirar") public String retirar(@PathVariable long id,@RequestParam long version,@RequestParam String motivo,RedirectAttributes flash) {
        gestion.retirar(id,version,motivo);flash.addFlashAttribute("exito","Libro retirado. Sus datos e historial se conservan.");return "redirect:/superadmin/catalogo";
    }
}
