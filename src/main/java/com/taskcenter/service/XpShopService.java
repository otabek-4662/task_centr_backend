package com.taskcenter.service;

import com.taskcenter.exception.*;
import com.taskcenter.model.*;
import com.taskcenter.repository.PlatformAuditRepository;
import com.taskcenter.repository.UserRepository;
import com.taskcenter.util.AppTime;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service @RequiredArgsConstructor
public class XpShopService {
    private static final Set<String> TYPES=Set.of("AVATAR_FRAME","BANNER","THEME","ACCENT","EFFECT");
    private final EntityManager em;
    private final UserRepository users;
    private final PlatformAuditRepository audit;
    private final XpService xp;

    public record ItemRequest(@NotBlank @Size(max=120) String name,
                              @NotBlank @Pattern(regexp="AVATAR_FRAME|BANNER|THEME|ACCENT|EFFECT") String type,
                              @Size(max=300) String description,
                              @Min(1) @Max(1000000) int priceXp,boolean active,
                              LocalDateTime expiresAt,
                              @Size(max=40) String requiredAchievement,
                              @Min(1) @Max(100) Integer requiredLevel,
                              @NotBlank @Size(max=500) String reason) {}
    public record PurchaseRequest(@NotBlank @Pattern(regexp="[a-z0-9][a-z0-9_-]{0,39}") String code) {}
    public record EquipRequest(@NotBlank @Pattern(regexp="AVATAR_FRAME|BANNER|THEME|ACCENT|EFFECT") String type,
                               @Pattern(regexp="[a-z0-9][a-z0-9_-]{0,39}") String code) {}
    public record ItemView(String code,String name,String type,String description,int priceXp,boolean active,
                           LocalDateTime expiresAt,String requiredAchievement,Integer requiredLevel,
                           boolean owned,boolean eligible) {}
    public record InventoryView(String code,String name,String type,int pricePaid,LocalDateTime acquiredAt,boolean equipped) {}
    public record ShopView(long availableXp,List<ItemView> items,List<InventoryView> inventory) {}

    private void requireAdmin(User actor){
        var auth=SecurityContextHolder.getContext().getAuthentication();
        if(actor==null||auth==null||!auth.isAuthenticated()||!(auth.getPrincipal() instanceof User principal)
                ||!Objects.equals(actor.getId(),principal.getId())
                ||auth.getAuthorities().stream().noneMatch(a->"ROLE_SUPER_ADMIN".equals(a.getAuthority())))
            throw new ForbiddenException("Faqat super admin");
    }
    private void lockOwner(String userId){
        var user=users.findForSecurityChange(userId).orElseThrow(()->new ResourceNotFoundException("Foydalanuvchi topilmadi"));
        if(user.isBlocked())throw new ForbiddenException("Hisob bloklangan");
    }
    private String string(String value,int max,String field,boolean optional){
        if(value==null||value.isBlank()){
            if(optional)return null;
            throw new BadRequestException(field+" bo‘sh");
        }
        if(value.length()>max)throw new BadRequestException(field+" juda uzun");
        return value.trim();
    }
    private void validCode(String code){
        if(code==null||!code.matches("[a-z0-9][a-z0-9_-]{0,39}"))throw new BadRequestException("Buyum kodi noto‘g‘ri");
    }
    private void validType(String type){if(type==null||!TYPES.contains(type))throw new BadRequestException("Bezak turi noto‘g‘ri");}
    private boolean active(XpCosmeticItem item,LocalDateTime now){
        return item.isActive()&&(item.getExpiresAt()==null||item.getExpiresAt().isAfter(now));
    }
    private boolean gate(XpCosmeticItem item,XpService.Summary summary,Set<String> earned){
        return (item.getRequiredAchievement()==null||earned.contains(item.getRequiredAchievement()))
            &&(item.getRequiredLevel()==null||(summary.level()!=null&&summary.level()>=item.getRequiredLevel()));
    }
    private Set<String> earned(XpService.Summary summary){
        return summary.achievements().stream().map(XpService.AchievementView::code).collect(Collectors.toSet());
    }
    private List<XpInventoryItem> inventory(String userId){
        return em.createQuery("select i from XpInventoryItem i where i.userId=:user order by i.acquiredAt desc,i.code",XpInventoryItem.class)
                .setParameter("user",userId).setMaxResults(100).getResultList();
    }
    private XpInventoryItem owned(String userId,String code){
        return em.createQuery("select i from XpInventoryItem i where i.userId=:user and i.code=:code",XpInventoryItem.class)
                .setParameter("user",userId).setParameter("code",code).setMaxResults(1).getResultStream().findFirst().orElse(null);
    }
    private ItemView view(XpCosmeticItem item,boolean active,boolean owned,boolean eligible){
        return new ItemView(item.getCode(),item.getName(),item.getType(),item.getDescription(),item.getPriceXp(),
                active,item.getExpiresAt(),item.getRequiredAchievement(),item.getRequiredLevel(),owned,eligible);
    }

    @Transactional
    public ItemView configure(User actor,String code,ItemRequest request){
        requireAdmin(actor);lockOwner(actor.getId());validCode(code);validType(request.type());
        String name=string(request.name(),120,"Nomi",false),description=string(request.description(),300,"Tavsif",true);
        String reason=string(request.reason(),500,"Sabab",false);
        if(request.priceXp()<1||request.priceXp()>1000000)throw new BadRequestException("Narx noto‘g‘ri");
        if(request.requiredLevel()!=null&&(request.requiredLevel()<1||request.requiredLevel()>100))throw new BadRequestException("Daraja noto‘g‘ri");
        String requirement=string(request.requiredAchievement(),40,"Yutuq kodi",true);
        if(requirement!=null&&em.find(XpAchievementRule.class,requirement)==null)throw new BadRequestException("Yutuq topilmadi");
        var item=em.find(XpCosmeticItem.class,code,LockModeType.PESSIMISTIC_WRITE);
        if(item==null){
            if(em.createQuery("select count(c) from XpCosmeticItem c",Long.class).getSingleResult()>=100)
                throw new BadRequestException("Kosmetik katalog limiti");
            item=new XpCosmeticItem();item.setCode(code);
        } else if(!request.type().equals(item.getType())) throw new ConflictException("Mavjud bezak turini almashtirib bo‘lmaydi");
        var version=XpCosmeticVersion.builder().code(code).name(name).type(request.type()).description(description)
                .priceXp(request.priceXp()).active(request.active()).expiresAt(request.expiresAt()).requiredAchievement(requirement)
                .requiredLevel(request.requiredLevel()).actorId(actor.getId()).reason(reason).createdAt(AppTime.nowUtc()).build();
        em.persist(version);
        boolean isNew=item.getCatalogVersion()==null;
        item.setName(name);item.setType(request.type());item.setDescription(description);item.setPriceXp(request.priceXp());item.setActive(request.active());
        item.setExpiresAt(request.expiresAt());item.setRequiredAchievement(requirement);item.setRequiredLevel(request.requiredLevel());
        item.setCatalogVersion(version.getId());if(isNew)em.persist(item);
        audit.save(new PlatformAuditEntry(actor.getId(),"XP_COSMETIC_CONFIGURED",code+":"+version.getId()));
        return view(item,active(item,AppTime.nowUtc()),false,false);
    }

    @Transactional(readOnly=true)
    public List<ItemView> adminCatalog(User actor){
        requireAdmin(actor);var now=AppTime.nowUtc();
        return em.createQuery("select c from XpCosmeticItem c order by c.code",XpCosmeticItem.class).setMaxResults(100).getResultList()
                .stream().map(c->view(c,active(c,now),false,false)).toList();
    }

    @Transactional(readOnly=true)
    public ShopView catalog(String userId){return shopView(userId);}

    private ShopView shopView(String userId){
        var summary=xp.summary(userId);var earned=earned(summary);
        var owned=inventory(userId);var ownedCodes=owned.stream().map(XpInventoryItem::getCode).collect(Collectors.toSet());
        var now=AppTime.nowUtc();
        var items=em.createQuery("select c from XpCosmeticItem c order by c.code",XpCosmeticItem.class).setMaxResults(100).getResultList().stream()
                .filter(c->active(c,now)||ownedCodes.contains(c.getCode()))
                .map(c->{boolean live=active(c,now),already=ownedCodes.contains(c.getCode());return view(c,live,already,
                        live&&!already&&gate(c,summary,earned)&&summary.availableXp()>=c.getPriceXp());}).toList();
        var views=owned.stream().map(i->new InventoryView(i.getCode(),i.getName(),i.getType(),i.getPricePaid(),i.getAcquiredAt(),i.isEquipped())).toList();
        return new ShopView(summary.availableXp(),items,views);
    }

    @Transactional
    public ShopView purchase(String userId,String code){
        validCode(code);lockOwner(userId);
        // Retry of an already-owned item never debits the wallet again (even if catalog changed).
        if(owned(userId,code)!=null)return shopView(userId);
        var item=em.find(XpCosmeticItem.class,code,LockModeType.PESSIMISTIC_READ);
        if(item==null||!active(item,AppTime.nowUtc()))throw new BadRequestException("Buyum mavjud emas");
        var summary=xp.summary(userId);
        if(!gate(item,summary,earned(summary)))throw new BadRequestException("Buyum sharti bajarilmagan");
        if(summary.availableXp()<item.getPriceXp())throw new BadRequestException("XP yetarli emas");
        var id=UUID.randomUUID().toString();var now=AppTime.nowUtc();
        var inventory=XpInventoryItem.builder().id(id).userId(userId).code(code).name(item.getName()).type(item.getType())
                .pricePaid(item.getPriceXp()).catalogVersion(item.getCatalogVersion()).acquiredAt(now).equipped(false).build();
        em.persist(inventory);
        em.persist(XpLedgerEntry.builder().id("PURCHASE:"+id).userId(userId).kind("PURCHASE")
                .amount(-((long)item.getPriceXp())).earnedAt(now).reason("Kosmetika: "+item.getName()).build());
        return shopView(userId);
    }

    @Transactional
    public ShopView equip(String userId,String type,String code){
        validType(type);lockOwner(userId);
        XpInventoryItem target=null;
        if(code!=null){
            validCode(code);target=owned(userId,code);
            if(target==null||!type.equals(target.getType()))throw new BadRequestException("Faqat olingan mos bezakni tanlang");
        }
        var present=em.createQuery("select i from XpInventoryItem i where i.userId=:user and i.type=:type and i.equipped=true",XpInventoryItem.class)
                .setParameter("user",userId).setParameter("type",type).getResultList();
        present.forEach(i->i.setEquipped(false));em.flush();
        if(target!=null)target.setEquipped(true);
        return shopView(userId);
    }
}
