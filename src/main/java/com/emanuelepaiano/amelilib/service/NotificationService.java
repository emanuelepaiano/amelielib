package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.dto.PreviewResponse;
import com.emanuelepaiano.amelielib.exception.ResourceNotFoundException;
import com.emanuelepaiano.amelielib.model.Member;
import com.emanuelepaiano.amelielib.repository.MemberRepository;
import org.springframework.stereotype.Service;

/**
 * NS2: email notification business logic (preview now, send in TNS2.3).
 * The controller stays thin: template lookup, member lookup and rendering
 * live here.
 */
@Service
public class NotificationService {

    private final TemplateService templateService;
    private final MemberRepository memberRepository;
    private final TemplateRenderer renderer;

    public NotificationService(TemplateService templateService, MemberRepository memberRepository,
                              TemplateRenderer renderer) {
        this.templateService = templateService;
        this.memberRepository = memberRepository;
        this.renderer = renderer;
    }

    /**
     * NS2 (TNS2.2): renders the template for the given member without
     * sending anything.
     *
     * @throws ResourceNotFoundException if the template id or the member id
     *                                   is unknown (404)
     */
    public PreviewResponse preview(String templateId, Long memberId) {
        TemplateService.Template template = templateService.get(templateId);
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Iscritto non trovato con ID " + memberId));
        TemplateRenderer.RenderedEmail rendered = renderer.render(template, member);
        return new PreviewResponse(rendered.subject(), rendered.body());
    }
}
